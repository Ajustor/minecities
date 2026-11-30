package com.ajustor.minecities.client.voice;

import com.ajustor.minecities.citizen.CitizenEntity;
import com.ajustor.minecities.client.config.ClientConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Les citoyens disent tout haut ce qu'affiche leur bulle, avec une voix du système, côté client
 * seulement. Quand une bulle apparaît à moins de 16 blocs, son texte (tel qu'il s'affiche, dans la
 * langue du mod) est synthétisé sur un fil à part, puis joué à la place du citoyen et le suit tant qu'il
 * parle. Une voix à la fois, deux répliques en attente au plus, jamais la même réplique d'un citoyen
 * deux fois en 30 secondes ; les sons déjà faits sont gardés en mémoire.
 *
 * <p>Muet pendant les scènes ({@code -Dminecities.voices=true} les fait parler quand même) et quand le
 * réglage « Voix des citoyens » est coupé.
 */
public final class CitizenVoices {
	/** La portée de la voix, comme celle de la bulle dans le chat. */
	private static final double EARSHOT = 16;
	private static final long REPEAT_MILLIS = 30_000;
	/** Une réplique qui attend plus longtemps (synthèse trop lente) n'est plus d'actualité. */
	private static final long STALE_MILLIS = 8_000;
	private static final int CACHE_SIZE = 48;
	/** Pendant les scènes, les citoyens se taisent, sauf demande expresse. */
	private static final boolean SCENES = FabricLoader.getInstance().isModLoaded("minecities-gametest")
			&& !Boolean.getBoolean("minecities.voices");

	private static final ExecutorService SYNTH = Executors.newSingleThreadExecutor(
			Thread.ofPlatform().daemon().name("MineCities voices").factory());
	private static final Map<String, WavFile.Pcm> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<String, WavFile.Pcm> eldest) {
			return size() > CACHE_SIZE;
		}
	};

	private static CompletableFuture<SpeechEngine> engine;
	private static final SpeechGate<Line> GATE = new SpeechGate<>(2, REPEAT_MILLIS);
	/** Ce que montrait la bulle de chaque citoyen proche au tick d'avant. */
	private static Map<Integer, String> heard = new HashMap<>();
	private static final Set<String> MISSING_LANGUAGES = new HashSet<>();
	private static ClientLevel level;
	private static Line speaking;
	private static VoicePlayer playing;
	private static boolean failed;

	private CitizenVoices() {
	}

	/** Une réplique : qui la dit, et le son, une fois fait. */
	private record Line(int entityId, long since, CompletableFuture<WavFile.Pcm> sound) {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(CitizenVoices::tick);
	}

	/**
	 * La voix d'un citoyen : hauteur et débit tirés de son identifiant, plus aiguë pour un enfant. Le genre
	 * du citoyen, une fois connu du client, se donne ici à la place de {@code Gender.ANY} : une voix de
	 * femme ou d'homme est alors choisie quand le système en a une de chaque.
	 */
	public static VoiceProfile voiceFor(CitizenEntity citizen) {
		return VoiceProfile.of(citizen.getUUID(), citizen.isBaby(), VoiceProfile.Gender.ANY);
	}

	private static boolean enabled() {
		return !SCENES && ClientConfig.get().voices() && ClientConfig.get().voiceVolume() > 0;
	}

	private static void tick(Minecraft mc) {
		if (!enabled() || mc.level == null || mc.player == null) {
			reset();
			return;
		}
		if (mc.level != level) {
			reset();
			level = mc.level;
		}
		if (engine == null) {
			engine = CompletableFuture.supplyAsync(SpeechEngine::detect, SYNTH);
		}
		SpeechEngine speech = engine.isDone() && !engine.isCompletedExceptionally() ? engine.join() : null;
		if (speech != null) {
			listen(mc, speech);
		}
		play(mc);
	}

	/** Repère les bulles apparues depuis le tick d'avant. */
	private static void listen(Minecraft mc, SpeechEngine speech) {
		Map<Integer, String> now = new HashMap<>();
		for (CitizenEntity citizen : mc.level.getEntitiesOfClass(CitizenEntity.class,
				mc.player.getBoundingBox().inflate(EARSHOT), c -> c.distanceToSqr(mc.player) <= EARSHOT * EARSHOT)) {
			String text = citizen.speech().map(Component::getString).orElse(null);
			if (text == null) {
				continue;
			}
			now.put(citizen.getId(), text);
			if (!text.equals(heard.get(citizen.getId()))) {
				offer(mc, speech, citizen, text);
			}
		}
		heard = now;
	}

	private static void offer(Minecraft mc, SpeechEngine speech, CitizenEntity citizen, String shown) {
		String text = SpeechText.clean(shown);
		if (text.isEmpty() || !GATE.fresh(citizen.getUUID(), text, System.currentTimeMillis())) {
			return;
		}
		// La langue de la bulle : celle du mod si elle est choisie, sinon celle du jeu.
		String language = ClientConfig.get().language().isEmpty() ? mc.options.languageCode : ClientConfig.get().language();
		VoiceProfile profile = voiceFor(citizen);
		OsVoice voice = VoicePicker.pick(speech.voices(), language, profile);
		if (voice == null) {
			if (MISSING_LANGUAGES.add(language)) {
				SpeechEngine.LOGGER.info("Voix des citoyens : pas de voix du système pour la langue {}", language);
			}
			return;
		}
		String key = voice.name() + "|" + profile.pitch() + "|" + profile.rate() + "|" + text;
		CompletableFuture<WavFile.Pcm> sound = CompletableFuture.supplyAsync(() -> synthesize(speech, key, text, voice, profile), SYNTH);
		GATE.push(new Line(citizen.getId(), System.currentTimeMillis(), sound));
	}

	/** Sur le fil de synthèse : le son de cette réplique, en mémoire ou fait maintenant ; {@code null} si raté. */
	private static WavFile.Pcm synthesize(SpeechEngine speech, String key, String text, OsVoice voice, VoiceProfile profile) {
		synchronized (CACHE) {
			WavFile.Pcm known = CACHE.get(key);
			if (known != null) {
				return known;
			}
		}
		try {
			WavFile.Pcm pcm = WavFile.read(speech.synthesize(text, voice, profile));
			synchronized (CACHE) {
				CACHE.put(key, pcm);
			}
			return pcm;
		} catch (Exception e) {
			// Une seule fois au journal : un moteur cassé ne doit pas le remplir.
			if (!failed) {
				failed = true;
				SpeechEngine.LOGGER.warn("Voix des citoyens : synthèse ratée ({})", speech.name(), e);
			}
			return null;
		}
	}

	/** Fait parler le suivant quand le précédent a fini. */
	private static void play(Minecraft mc) {
		float gain = mc.options.getFinalSoundSourceVolume(SoundSource.VOICE) * ClientConfig.get().voiceVolume() / 100f;
		if (playing != null) {
			Entity speaker = level.getEntity(speaking.entityId());
			if (playing.follow(speaker, gain, mc.isPaused())) {
				return;
			}
			playing.release();
			playing = null;
			speaking = null;
		}
		Line next = GATE.peek();
		if (next == null || mc.isPaused()) {
			return;
		}
		if (!next.sound().isDone()) {
			if (System.currentTimeMillis() - next.since() > STALE_MILLIS) {
				GATE.poll();
			}
			return;
		}
		GATE.poll();
		WavFile.Pcm pcm = next.sound().join();
		Entity speaker = level.getEntity(next.entityId());
		if (pcm == null || speaker == null || speaker.distanceToSqr(mc.player) > EARSHOT * EARSHOT) {
			return;
		}
		playing = VoicePlayer.play(pcm, speaker, gain);
		speaking = playing != null ? next : null;
	}

	/** Se tait et oublie tout (monde quitté, réglage coupé). */
	private static void reset() {
		if (playing != null) {
			playing.release();
			playing = null;
		}
		speaking = null;
		level = null;
		heard = new HashMap<>();
		GATE.clear();
	}
}
