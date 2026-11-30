package com.ajustor.minecities.client.voice;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Le moteur de synthèse vocale du système : Windows (PowerShell et System.Speech), macOS ({@code say}),
 * Linux ({@code espeak-ng} ou {@code espeak}). Il écrit un fichier WAV qu'on lit ensuite. Le texte passe
 * toujours par un fichier, jamais par la ligne de commande : rien de ce que dit un citoyen ne peut
 * devenir une commande.
 */
public interface SpeechEngine {
	Logger LOGGER = LoggerFactory.getLogger("minecities");

	/** Son nom, pour le journal. */
	String name();

	/** Les voix installées. */
	List<OsVoice> voices();

	/** Le texte lu par cette voix, en WAV. Lent : jamais sur le fil du rendu. */
	byte[] synthesize(String text, OsVoice voice, VoiceProfile profile) throws IOException;

	/** Le moteur de ce système, ou {@code null} s'il n'y en a pas (une ligne au journal, c'est tout). */
	static SpeechEngine detect() {
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		SpeechEngine engine = null;
		try {
			if (os.contains("win")) {
				engine = WindowsSpeech.start();
			} else if (os.contains("mac")) {
				engine = MacSpeech.detect();
			} else {
				engine = LinuxSpeech.detect();
			}
		} catch (IOException | RuntimeException e) {
			LOGGER.debug("Synthèse vocale indisponible", e);
		}
		if (engine == null || engine.voices().isEmpty()) {
			LOGGER.info("Voix des citoyens : aucun moteur de synthèse vocale sur ce système, les citoyens restent muets");
			if (engine instanceof AutoCloseable closeable) {
				try {
					closeable.close();
				} catch (Exception ignored) {
					// Rien à faire : il n'a jamais servi.
				}
			}
			return null;
		}
		LOGGER.info("Voix des citoyens : {} ({} voix)", engine.name(), engine.voices().size());
		return engine;
	}

	/** Le dossier de travail : les fichiers de texte et de son, effacés aussitôt lus. */
	static Path workDir() throws IOException {
		return WorkDir.get();
	}

	/** Lance une commande, attend sa fin ({@code timeoutSeconds} au plus) et rend ce qu'elle a écrit. */
	static String run(List<String> command, long timeoutSeconds) throws IOException {
		Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
		process.getOutputStream().close();
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		Thread reader = Thread.ofVirtual().start(() -> {
			try (InputStream in = process.getInputStream()) {
				in.transferTo(out);
			} catch (IOException ignored) {
				// Le processus a été arrêté.
			}
		});
		try {
			if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
				process.destroyForcibly();
				throw new IOException(command.getFirst() + " ne répond pas");
			}
			reader.join(1000);
		} catch (InterruptedException e) {
			process.destroyForcibly();
			Thread.currentThread().interrupt();
			throw new IOException("interrompu", e);
		}
		if (process.exitValue() != 0) {
			throw new IOException(command.getFirst() + " a échoué (" + process.exitValue() + ")");
		}
		return out.toString(StandardCharsets.UTF_8);
	}

	/** Le dossier de travail, créé une fois. */
	final class WorkDir {
		private static Path dir;

		private WorkDir() {
		}

		static synchronized Path get() throws IOException {
			if (dir == null || !Files.isDirectory(dir)) {
				dir = Files.createTempDirectory("minecities-voices");
				dir.toFile().deleteOnExit();
			}
			return dir;
		}
	}

	/** Lit puis efface un fichier de son. */
	static byte[] consume(Path file) throws IOException {
		try {
			return Files.readAllBytes(file);
		} finally {
			Files.deleteIfExists(file);
		}
	}
}
