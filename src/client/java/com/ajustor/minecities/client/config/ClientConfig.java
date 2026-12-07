package com.ajustor.minecities.client.config;

import com.ajustor.minecities.MineCities;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Les réglages du joueur, dans {@code config/minecities-client.json}, modifiables depuis le menu des
 * mods (Mod Menu). Le fichier est créé au premier lancement ; une clé absente reprend sa valeur par
 * défaut.
 *
 * @param language    la langue des textes du mod seuls (« fr_fr », « en_us »…), indépendante de celle du
 *                    jeu ; vide : celle du jeu
 * @param voices      les citoyens disent tout haut ce qu'affiche leur bulle (voix du système)
 * @param voiceVolume le volume de ces voix, de 0 à 100 %, sous celui de « Voix » des réglages du son
 * @param muteVillagers les villageois (et les citoyens qui en empruntent les sons) se taisent : plus de
 *                      « hmm », de cris ni de sons de commerce
 */
public record ClientConfig(String language, boolean voices, int voiceVolume, boolean muteVillagers) {
	public static final ClientConfig DEFAULT = new ClientConfig("", true, 100, false);
	/** La langue de référence du mod : sous toutes les autres, pour les clés qui leur manqueraient. */
	public static final String BASE_LANGUAGE = "en_us";
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static ClientConfig current = DEFAULT;

	public ClientConfig {
		language = language == null ? "" : language;
		voiceVolume = Math.clamp(voiceVolume, 0, 100);
	}

	public static ClientConfig get() {
		return current;
	}

	public ClientConfig withLanguage(String value) {
		return new ClientConfig(value, voices, voiceVolume, muteVillagers);
	}

	public ClientConfig withVoices(boolean value) {
		return new ClientConfig(language, value, voiceVolume, muteVillagers);
	}

	public ClientConfig withVoiceVolume(int value) {
		return new ClientConfig(language, voices, value, muteVillagers);
	}

	public ClientConfig withMuteVillagers(boolean value) {
		return new ClientConfig(language, voices, voiceVolume, value);
	}

	/**
	 * Les fichiers de langue du mod à poser par-dessus ceux du jeu, dans l'ordre : rien si le mod suit
	 * la langue du jeu ; sinon la langue de référence, puis celle choisie.
	 */
	public List<String> overlay() {
		if (language.isEmpty()) {
			return List.of();
		}
		return language.equals(BASE_LANGUAGE) ? List.of(BASE_LANGUAGE) : List.of(BASE_LANGUAGE, language);
	}

	public static ClientConfig fromJson(JsonObject json) {
		return new ClientConfig(json.has("language") ? json.get("language").getAsString() : DEFAULT.language(),
				json.has("voices") ? json.get("voices").getAsBoolean() : DEFAULT.voices(),
				json.has("voice_volume") ? json.get("voice_volume").getAsInt() : DEFAULT.voiceVolume(),
				json.has("mute_villagers") ? json.get("mute_villagers").getAsBoolean() : DEFAULT.muteVillagers());
	}

	public JsonObject toJson() {
		JsonObject out = new JsonObject();
		out.addProperty("language", language);
		out.addProperty("voices", voices);
		out.addProperty("voice_volume", voiceVolume);
		out.addProperty("mute_villagers", muteVillagers);
		return out;
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("minecities-client.json");
	}

	public static void load() {
		Path file = file();
		try {
			if (Files.exists(file)) {
				current = fromJson(JsonParser.parseString(Files.readString(file)).getAsJsonObject());
			}
		} catch (IOException | RuntimeException e) {
			MineCities.LOGGER.error("Configuration {} illisible : valeurs par défaut", file, e);
			current = DEFAULT;
		}
		save(current);
	}

	/** Retient ces réglages et les écrit dans le fichier. */
	public static void save(ClientConfig config) {
		current = config;
		Path file = file();
		try {
			Files.createDirectories(file.getParent());
			Files.writeString(file, GSON.toJson(config.toJson()));
		} catch (IOException e) {
			MineCities.LOGGER.error("Impossible d'écrire {}", file, e);
		}
	}
}
