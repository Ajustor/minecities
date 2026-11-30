package com.ajustor.minecities.client.voice;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Linux : {@code espeak-ng} (ou l'ancien {@code espeak}) s'il est dans le PATH, le texte lu dans un
 * fichier en UTF-8, le son écrit en WAV. Sans lui, les citoyens restent muets.
 */
final class LinuxSpeech implements SpeechEngine {
	/** Le débit d'espeak, en mots par minute. */
	private static final int WORDS_PER_MINUTE = 165;

	private final String command;
	private final List<OsVoice> voices;
	private final AtomicInteger counter = new AtomicInteger();

	private LinuxSpeech(String command, List<OsVoice> voices) {
		this.command = command;
		this.voices = voices;
	}

	static LinuxSpeech detect() {
		for (String command : List.of("espeak-ng", "espeak")) {
			try {
				return new LinuxSpeech(command, parseVoices(SpeechEngine.run(List.of(command, "--voices"), 10)));
			} catch (IOException e) {
				// Pas celui-là.
			}
		}
		return null;
	}

	/**
	 * La liste d'{@code espeak --voices} : « Pty Language Age/Gender VoiceName File Other Languages »,
	 * puis une ligne par voix (« 5  fr-fr  --/M  French_(France)  roa/fr »).
	 */
	static List<OsVoice> parseVoices(String listing) {
		List<OsVoice> out = new ArrayList<>();
		for (String line : listing.split("\\R")) {
			String[] cols = line.strip().split("\\s+");
			if (cols.length < 4 || !cols[0].matches("\\d+")) {
				continue;
			}
			String gender = cols[2].substring(cols[2].indexOf('/') + 1);
			out.add(new OsVoice(cols[1], cols[1], switch (gender) {
				case "F" -> VoiceProfile.Gender.FEMALE;
				case "M" -> VoiceProfile.Gender.MALE;
				default -> VoiceProfile.Gender.ANY;
			}));
		}
		return out;
	}

	@Override
	public String name() {
		return "Linux (" + command + ")";
	}

	@Override
	public List<OsVoice> voices() {
		return voices;
	}

	@Override
	public byte[] synthesize(String text, OsVoice voice, VoiceProfile profile) throws IOException {
		Path dir = SpeechEngine.workDir();
		int n = counter.getAndIncrement();
		Path in = dir.resolve("line-" + n + ".txt");
		Path wav = dir.resolve("line-" + n + ".wav");
		try {
			Files.writeString(in, text, StandardCharsets.UTF_8);
			// Hauteur de 0 à 99 (50 par défaut).
			int pitch = Math.clamp(50 + profile.pitch(), 0, 99);
			int speed = WORDS_PER_MINUTE * (100 + profile.rate()) / 100;
			SpeechEngine.run(List.of(command, "-b", "1", "-v", voice.name(), "-p", Integer.toString(pitch),
					"-s", Integer.toString(speed), "-w", wav.toAbsolutePath().toString(),
					"-f", in.toAbsolutePath().toString()), 20);
			return SpeechEngine.consume(wav);
		} finally {
			Files.deleteIfExists(in);
			Files.deleteIfExists(wav);
		}
	}
}
