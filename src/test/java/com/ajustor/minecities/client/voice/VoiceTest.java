package com.ajustor.minecities.client.voice;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** La voix des citoyens : texte, SSML, choix de la voix, lecture du WAV, anti-bavardage. */
class VoiceTest {
	private static final VoiceProfile ADULT = VoiceProfile.of(new UUID(1, 2), false, VoiceProfile.Gender.ANY);

	@Test
	void textIsCleanedAndCut() {
		assertEquals("J'ai faim !", SpeechText.clean("  §eJ'ai\n faim  ! "));
		assertEquals("", SpeechText.clean(null));
		String long1 = "Il me faut du bois. " + "Encore et encore du bois pour finir le chantier ".repeat(4);
		assertEquals("Il me faut du bois.", SpeechText.clean(long1).substring(0, 19));
		String cut = SpeechText.clean("mot ".repeat(60));
		assertTrue(cut.length() <= SpeechText.MAX_LENGTH, cut);
		assertTrue(cut.endsWith("mot"), cut);
		// Une phrase finie assez loin : on s'arrête là.
		String sentences = "a".repeat(50) + ". " + "b".repeat(100);
		assertEquals("a".repeat(50) + ".", SpeechText.clean(sentences));
	}

	@Test
	void ssmlEscapesText() {
		assertEquals("&lt;b&gt; &amp; &quot;x&quot; l&apos;eau", SpeechText.escapeXml("<b> & \"x\" l'eau\u0001"));
		OsVoice voice = new OsVoice("Microsoft \"Hortense\"", "fr-FR", VoiceProfile.Gender.FEMALE);
		String ssml = SpeechText.ssml("</speak><audio src='x'/>", voice, new VoiceProfile(0, -5, 12, VoiceProfile.Gender.ANY));
		assertFalse(ssml.contains("<audio"), ssml);
		assertTrue(ssml.contains("xml:lang=\"fr-FR\""), ssml);
		assertTrue(ssml.contains("name=\"Microsoft &quot;Hortense&quot;\""), ssml);
		assertTrue(ssml.contains("pitch=\"-5%\" rate=\"+12%\""), ssml);
		assertTrue(ssml.endsWith("</prosody></voice></speak>"), ssml);
	}

	@Test
	void profileIsStableAndChildrenSpeakHigher() {
		UUID id = UUID.randomUUID();
		assertEquals(VoiceProfile.of(id, false, VoiceProfile.Gender.ANY), VoiceProfile.of(id, false, VoiceProfile.Gender.ANY));
		for (int i = 0; i < 200; i++) {
			UUID any = UUID.randomUUID();
			VoiceProfile adult = VoiceProfile.of(any, false, VoiceProfile.Gender.ANY);
			VoiceProfile child = VoiceProfile.of(any, true, VoiceProfile.Gender.ANY);
			assertTrue(adult.pitch() >= -12 && adult.pitch() <= 12, adult.toString());
			assertTrue(adult.rate() >= -8 && adult.rate() <= 12, adult.toString());
			assertTrue(child.pitch() >= 30, child.toString());
		}
	}

	@Test
	void voiceMatchesLanguage() {
		OsVoice hortense = new OsVoice("Microsoft Hortense Desktop", "fr-FR", VoiceProfile.Gender.FEMALE);
		OsVoice paul = new OsVoice("Microsoft Paul", "fr-FR", VoiceProfile.Gender.MALE);
		OsVoice quebec = new OsVoice("Sylvie", "fr_CA", VoiceProfile.Gender.FEMALE);
		OsVoice zira = new OsVoice("Microsoft Zira Desktop", "en-US", VoiceProfile.Gender.FEMALE);
		OsVoice david = new OsVoice("Microsoft David Desktop", "en-US", VoiceProfile.Gender.MALE);
		List<OsVoice> voices = List.of(zira, hortense, quebec, david, paul);
		assertTrue(List.of(hortense, paul).contains(VoicePicker.pick(voices, "fr_fr", ADULT)));
		assertEquals(quebec, VoicePicker.pick(List.of(zira, quebec), "fr_fr", ADULT));
		assertTrue(List.of(zira, david).contains(VoicePicker.pick(voices, "en_us", ADULT)));
		assertEquals(zira, VoicePicker.pick(voices, "en_gb", new VoiceProfile(0, 0, 0, VoiceProfile.Gender.FEMALE)));
		assertEquals(paul, VoicePicker.pick(voices, "fr_fr", new VoiceProfile(7, 0, 0, VoiceProfile.Gender.MALE)));
		// Pas de voix allemande : pas une voix française à la place.
		assertNull(VoicePicker.pick(voices, "de_de", ADULT));
		assertNull(VoicePicker.pick(List.of(), "fr_fr", ADULT));
		// Toujours la même pour un citoyen, et pas la même pour tous.
		assertEquals(VoicePicker.pick(voices, "fr_fr", ADULT), VoicePicker.pick(voices, "fr_fr", ADULT));
		assertEquals(2, java.util.stream.IntStream.range(0, 20)
				.mapToObj(i -> VoicePicker.pick(voices, "fr-FR", new VoiceProfile(i, 0, 0, VoiceProfile.Gender.ANY)))
				.distinct().count());
	}

	@Test
	void voiceListsAreParsed() {
		// WinRT d'abord ; la même voix de System.Speech (« … Desktop ») ne compte pas deux fois.
		java.util.Map<OsVoice, Boolean> windows = WindowsSpeech.parseVoices(List.of(
				"VOICE|rt|Microsoft Hortense|fr-FR|Female", "VOICE|rt|Microsoft Paul|fr-FR|Male", "bruit",
				"VOICE|sapi|Microsoft Hortense Desktop|fr-FR|Female", "VOICE|sapi|Microsoft David Desktop|en-US|Male"));
		assertEquals(List.of(new OsVoice("Microsoft Hortense", "fr-FR", VoiceProfile.Gender.FEMALE),
						new OsVoice("Microsoft Paul", "fr-FR", VoiceProfile.Gender.MALE),
						new OsVoice("Microsoft David Desktop", "en-US", VoiceProfile.Gender.MALE)),
				List.copyOf(windows.keySet()));
		assertEquals(List.of(true, true, false), List.copyOf(windows.values()));
		assertEquals(List.of(new OsVoice("Thomas", "fr_FR", VoiceProfile.Gender.ANY),
						new OsVoice("Eddy (French (France))", "fr_FR", VoiceProfile.Gender.ANY)),
				MacSpeech.parseVoices("Thomas              fr_FR    # Bonjour, je m’appelle Thomas.\n"
						+ "Eddy (French (France)) fr_FR    # Bonjour !\n"));
		assertEquals(List.of(new OsVoice("fr-fr", "fr-fr", VoiceProfile.Gender.MALE),
						new OsVoice("en-us", "en-us", VoiceProfile.Gender.FEMALE)),
				LinuxSpeech.parseVoices("Pty Language       Age/Gender VoiceName          File                 Other Languages\n"
						+ " 5  fr-fr           --/M      French_(France)    roa/fr\n"
						+ " 2  en-us           --/F      English_(America)  gmw/en-US\n"));
	}

	@Test
	void wavIsReadAsMono16() throws Exception {
		WavFile.Pcm mono = WavFile.read(wav(1, 16, 22050, new short[]{0, 1000, -1000, 32767}, true));
		assertEquals(22050, mono.sampleRate());
		assertEquals(List.of((short) 0, (short) 1000, (short) -1000, (short) 32767), boxed(mono.samples()));
		// Stéréo : la moyenne des deux voies.
		WavFile.Pcm stereo = WavFile.read(wav(2, 16, 16000, new short[]{100, 300, -200, 0}, false));
		assertEquals(List.of((short) 200, (short) -100), boxed(stereo.samples()));
		// 8 bits non signés : 128 est le silence.
		WavFile.Pcm eight = WavFile.read(wav(1, 8, 8000, new short[]{128, 255, 0}, false));
		assertEquals(List.of((short) 0, (short) (127 << 8), (short) (-128 << 8)), boxed(eight.samples()));
		assertThrows(java.io.IOException.class, () -> WavFile.read("pas du tout un son".getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void gateLimitsChatter() {
		SpeechGate<String> gate = new SpeechGate<>(2, 30_000);
		UUID a = new UUID(0, 1);
		UUID b = new UUID(0, 2);
		assertTrue(gate.fresh(a, "J'ai faim", 0));
		assertFalse(gate.fresh(a, "J'ai faim", 29_999));
		assertTrue(gate.fresh(b, "J'ai faim", 1_000));
		assertTrue(gate.fresh(a, "Bonjour", 1_000));
		assertTrue(gate.fresh(a, "J'ai faim", 30_000));
		// Deux en attente au plus : la plus ancienne cède sa place.
		assertNull(gate.push("un"));
		assertNull(gate.push("deux"));
		assertEquals("un", gate.push("trois"));
		assertEquals("deux", gate.poll());
		assertEquals("trois", gate.peek());
		gate.clear();
		assertEquals(0, gate.waiting());
		assertTrue(gate.fresh(a, "Bonjour", 2_000));
	}

	/** Sur Windows, la vraie synthèse : PowerShell, System.Speech, un WAV qu'on sait lire. */
	@Test
	@EnabledOnOs(OS.WINDOWS)
	void windowsSpeaks() throws Exception {
		WindowsSpeech speech;
		try {
			speech = WindowsSpeech.start();
		} catch (java.io.IOException e) {
			assumeTrue(false, "PowerShell indisponible : " + e.getMessage());
			return;
		}
		try {
			System.out.println("Voix de Windows : " + speech.voices());
			assumeTrue(!speech.voices().isEmpty(), "aucune voix installée");
			// Chaque voix installée (WinRT comme System.Speech) lit un texte piégé, hauteur et débit réglés.
			for (OsVoice voice : speech.voices()) {
				WavFile.Pcm pcm = WavFile.read(speech.synthesize("Bonjour & bienvenue <chez> \"nous\" ; $(calc)", voice,
						VoiceProfile.of(new UUID(3, 4), true, VoiceProfile.Gender.ANY)));
				System.out.println(voice.name() + " : " + pcm.sampleRate() + " Hz, " + pcm.millis() + " ms");
				assertTrue(pcm.sampleRate() >= 8000, voice + " : " + pcm.sampleRate() + " Hz");
				assertTrue(pcm.millis() > 500, voice + " : " + pcm.millis() + " ms");
				assertNotEquals(0, java.util.Arrays.stream(boxed(pcm.samples()).toArray(Short[]::new)).filter(s -> s != 0).count());
			}
			// Le débit du SSML est bien suivi : plus vite, plus court.
			OsVoice first = speech.voices().getFirst();
			long slow = WavFile.read(speech.synthesize("Une phrase assez longue pour bien mesurer le débit de la voix.",
					first, new VoiceProfile(0, 0, -20, VoiceProfile.Gender.ANY))).millis();
			long fast = WavFile.read(speech.synthesize("Une phrase assez longue pour bien mesurer le débit de la voix.",
					first, new VoiceProfile(0, 0, 40, VoiceProfile.Gender.ANY))).millis();
			assertTrue(fast < slow, first + " : " + fast + " ms vite, " + slow + " ms lentement");
			// Un homme pour le français, quand Windows en a un (Paul, voix WinRT).
			if (speech.voices().stream().anyMatch(v -> v.name().equals("Microsoft Paul"))) {
				assertEquals("Microsoft Paul", VoicePicker.pick(speech.voices(), "fr_fr",
						new VoiceProfile(0, 0, 0, VoiceProfile.Gender.MALE)).name());
			}
		} finally {
			speech.close();
		}
	}

	private static List<Short> boxed(short[] samples) {
		List<Short> out = new java.util.ArrayList<>();
		for (short s : samples) {
			out.add(s);
		}
		return out;
	}

	/** Un petit WAV ; {@code extra} glisse un bloc LIST de taille impaire avant les données. */
	private static byte[] wav(int channels, int bits, int rate, short[] samples, boolean extra) {
		int dataSize = samples.length * bits / 8;
		ByteBuffer data = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN);
		for (short s : samples) {
			if (bits == 16) {
				data.putShort(s);
			} else {
				data.put((byte) s);
			}
		}
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ByteBuffer header = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN);
		header.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(0).put("WAVE".getBytes(StandardCharsets.US_ASCII));
		header.put("fmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short) 1).putShort((short) channels)
				.putInt(rate).putInt(rate * channels * bits / 8).putShort((short) (channels * bits / 8)).putShort((short) bits);
		out.writeBytes(header.array());
		if (extra) {
			out.writeBytes("LIST".getBytes(StandardCharsets.US_ASCII));
			out.writeBytes(new byte[]{3, 0, 0, 0, 'a', 'b', 'c', 0});
		}
		out.writeBytes("data".getBytes(StandardCharsets.US_ASCII));
		out.writeBytes(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(dataSize).array());
		out.writeBytes(data.array());
		return out.toByteArray();
	}
}
