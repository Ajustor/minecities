package com.ajustor.minecities.client.voice;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Windows : un PowerShell lancé une fois, qui garde System.Speech chargé. On lui donne, ligne par ligne,
 * le chemin d'un fichier SSML (le texte échappé, la voix, la hauteur et le débit) et celui du WAV à
 * écrire ; il répond {@code OK} ou {@code ERR}. Le script passe en {@code -EncodedCommand} : pas de
 * fichier à exécuter, pas de stratégie d'exécution à contourner.
 */
final class WindowsSpeech implements SpeechEngine, AutoCloseable {
	/** Le script : la liste des voix, puis une synthèse par ligne lue. */
	private static final String SCRIPT = String.join("\n",
			"$ErrorActionPreference = 'Stop'",
			"try { [Console]::InputEncoding = New-Object System.Text.UTF8Encoding $false } catch {}",
			"try { [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false } catch {}",
			"Add-Type -AssemblyName System.Speech",
			"$s = New-Object System.Speech.Synthesis.SpeechSynthesizer",
			"foreach ($i in $s.GetInstalledVoices()) { if ($i.Enabled) { $v = $i.VoiceInfo;"
					+ " [Console]::Out.WriteLine('VOICE|' + $v.Name + '|' + $v.Culture.Name + '|' + $v.Gender) } }",
			"[Console]::Out.WriteLine('READY'); [Console]::Out.Flush()",
			"$f = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(22050,"
					+ " [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)",
			"while ($null -ne ($line = [Console]::In.ReadLine())) {",
			"  $p = $line.Split('|')",
			"  try {",
			"    $s.SetOutputToWaveFile($p[1], $f)",
			"    $s.SpeakSsml([IO.File]::ReadAllText($p[0], [Text.Encoding]::UTF8))",
			"    $s.SetOutputToNull()",
			"    [Console]::Out.WriteLine('OK')",
			"  } catch {",
			"    try { $s.SetOutputToNull() } catch {}",
			"    [Console]::Out.WriteLine('ERR|' + ($_.Exception.Message -replace '[\\r\\n]+', ' '))",
			"  }",
			"  [Console]::Out.Flush()",
			"}");
	private static final long START_SECONDS = 30;
	private static final long SPEAK_SECONDS = 20;

	private Process process;
	private Writer input;
	private final BlockingQueue<String> output = new LinkedBlockingQueue<>();
	private List<OsVoice> voices = List.of();
	private int counter;

	private WindowsSpeech() {
	}

	static WindowsSpeech start() throws IOException {
		WindowsSpeech speech = new WindowsSpeech();
		speech.launch();
		return speech;
	}

	/** Les lignes {@code VOICE|nom|culture|genre} du script. */
	static List<OsVoice> parseVoices(List<String> lines) {
		List<OsVoice> out = new ArrayList<>();
		for (String line : lines) {
			String[] parts = line.split("\\|");
			if (parts.length >= 4 && parts[0].equals("VOICE") && !parts[1].isBlank()) {
				out.add(new OsVoice(parts[1].strip(), parts[2].strip(), switch (parts[3].strip()) {
					case "Female" -> VoiceProfile.Gender.FEMALE;
					case "Male" -> VoiceProfile.Gender.MALE;
					default -> VoiceProfile.Gender.ANY;
				}));
			}
		}
		return out;
	}

	private void launch() throws IOException {
		String encoded = Base64.getEncoder().encodeToString(SCRIPT.getBytes(StandardCharsets.UTF_16LE));
		process = new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive",
				"-EncodedCommand", encoded)
				.redirectError(ProcessBuilder.Redirect.DISCARD)
				.start();
		input = new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8);
		output.clear();
		Process mine = process;
		Thread.ofPlatform().daemon().name("MineCities voices (PowerShell)").start(() -> {
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(mine.getInputStream(), StandardCharsets.UTF_8))) {
				String line;
				while ((line = reader.readLine()) != null) {
					output.add(line.strip());
				}
			} catch (IOException ignored) {
				// Le processus s'est arrêté.
			}
		});
		List<String> lines = new ArrayList<>();
		while (true) {
			String line = next(START_SECONDS);
			if (line.equals("READY")) {
				break;
			}
			lines.add(line);
		}
		voices = parseVoices(lines);
	}

	private String next(long seconds) throws IOException {
		try {
			String line = output.poll(seconds, TimeUnit.SECONDS);
			if (line == null) {
				close();
				throw new IOException("PowerShell ne répond pas");
			}
			return line;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			close();
			throw new IOException("interrompu", e);
		}
	}

	@Override
	public String name() {
		return "Windows (System.Speech)";
	}

	@Override
	public List<OsVoice> voices() {
		return voices;
	}

	@Override
	public synchronized byte[] synthesize(String text, OsVoice voice, VoiceProfile profile) throws IOException {
		if (process == null || !process.isAlive()) {
			// Une seule relance : s'il s'arrête encore, l'appel échoue.
			launch();
		}
		Path dir = SpeechEngine.workDir();
		int n = counter++;
		Path ssml = dir.resolve("line-" + n + ".xml");
		Path wav = dir.resolve("line-" + n + ".wav");
		try {
			Files.writeString(ssml, SpeechText.ssml(text, voice, profile), StandardCharsets.UTF_8);
			input.write(ssml.toAbsolutePath() + "|" + wav.toAbsolutePath() + "\n");
			input.flush();
			String answer = next(SPEAK_SECONDS);
			if (!answer.equals("OK")) {
				throw new IOException("System.Speech : " + answer);
			}
			return SpeechEngine.consume(wav);
		} finally {
			Files.deleteIfExists(ssml);
			Files.deleteIfExists(wav);
		}
	}

	@Override
	public synchronized void close() {
		if (process != null) {
			process.destroyForcibly();
			process = null;
		}
	}
}
