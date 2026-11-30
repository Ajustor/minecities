package com.ajustor.minecities.client.voice;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * macOS : {@code say}, le texte lu dans un fichier, le son écrit en WAV 16 bits. {@code say} ne règle
 * pas la hauteur : seuls la voix et le débit changent d'un citoyen à l'autre.
 */
final class MacSpeech implements SpeechEngine {
	/** « Thomas              fr_FR    # Bonjour… », « Eddy (French (France)) fr_FR    # … ». */
	private static final Pattern VOICE = Pattern.compile("^(.+?)\\s+([a-z]{2,3}[_-][A-Za-z0-9_-]+)\\s+#.*$");
	/** Le débit de {@code say}, en mots par minute. */
	private static final int WORDS_PER_MINUTE = 180;

	private final List<OsVoice> voices;
	private final AtomicInteger counter = new AtomicInteger();

	private MacSpeech(List<OsVoice> voices) {
		this.voices = voices;
	}

	static MacSpeech detect() throws IOException {
		return new MacSpeech(parseVoices(SpeechEngine.run(List.of("say", "-v", "?"), 15)));
	}

	static List<OsVoice> parseVoices(String listing) {
		List<OsVoice> out = new ArrayList<>();
		for (String line : listing.split("\\R")) {
			Matcher m = VOICE.matcher(line.strip());
			if (m.matches()) {
				out.add(new OsVoice(m.group(1).strip(), m.group(2), VoiceProfile.Gender.ANY));
			}
		}
		return out;
	}

	@Override
	public String name() {
		return "macOS (say)";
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
			// Les commandes intégrées de say (« [[ … ]] ») ne passent pas.
			Files.writeString(in, text.replace("[[", "(").replace("]]", ")"), StandardCharsets.UTF_8);
			int rate = WORDS_PER_MINUTE * (100 + profile.rate()) / 100;
			SpeechEngine.run(List.of("say", "-v", voice.name(), "-r", Integer.toString(rate),
					"--file-format=WAVE", "--data-format=LEI16@22050",
					"-o", wav.toAbsolutePath().toString(), "-f", in.toAbsolutePath().toString()), 20);
			return SpeechEngine.consume(wav);
		} finally {
			Files.deleteIfExists(in);
			Files.deleteIfExists(wav);
		}
	}
}
