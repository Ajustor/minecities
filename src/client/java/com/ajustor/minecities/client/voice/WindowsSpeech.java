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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Windows : un PowerShell lancé une fois, qui garde ses moteurs chargés. D'abord les voix de Windows 10
 * et suivants (WinRT, {@code Windows.Media.SpeechSynthesis} : Julie, Paul, Mark…), puis celles de
 * System.Speech (les voix « Desktop ») qui ne font pas doublon ; si WinRT manque, System.Speech seul.
 * On lui donne, ligne par ligne, le moteur, le chemin d'un fichier SSML (le texte échappé, la voix, la
 * hauteur et le débit), celui du WAV à écrire et le nom de la voix ; il répond {@code OK} ou {@code ERR}.
 * Le script passe en {@code -EncodedCommand} : pas de fichier à exécuter, pas de stratégie d'exécution à
 * contourner.
 */
final class WindowsSpeech implements SpeechEngine, AutoCloseable {
	/** Le script : la liste des voix ({@code VOICE|rt|…} puis {@code VOICE|sapi|…}), puis une synthèse par ligne lue. */
	private static final String SCRIPT = """
			$ErrorActionPreference = 'Stop'
			try { [Console]::InputEncoding = New-Object System.Text.UTF8Encoding $false } catch {}
			try { [Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false } catch {}
			function Await($op, [Type]$type) {
			  $task = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
			  if (-not $task.Wait(15000)) { throw 'WinRT ne répond pas' }
			  $task.Result
			}
			$rt = $null
			$rtVoices = @{}
			try {
			  Add-Type -AssemblyName System.Runtime.WindowsRuntime
			  $null = [Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType = WindowsRuntime]
			  $rtType = [Windows.Media.SpeechSynthesis.SpeechSynthesizer, Windows.Media.SpeechSynthesis, ContentType = WindowsRuntime]
			  $asTask = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
			  $rt = New-Object Windows.Media.SpeechSynthesis.SpeechSynthesizer
			  foreach ($v in $rtType::AllVoices) {
			    $rtVoices[$v.DisplayName] = $v
			    [Console]::Out.WriteLine('VOICE|rt|' + $v.DisplayName + '|' + $v.Language + '|' + $v.Gender)
			  }
			} catch { $rt = $null }
			$s = $null
			try {
			  Add-Type -AssemblyName System.Speech
			  $s = New-Object System.Speech.Synthesis.SpeechSynthesizer
			  $f = New-Object System.Speech.AudioFormat.SpeechAudioFormatInfo(22050, [System.Speech.AudioFormat.AudioBitsPerSample]::Sixteen, [System.Speech.AudioFormat.AudioChannel]::Mono)
			  foreach ($i in $s.GetInstalledVoices()) { if ($i.Enabled) { $v = $i.VoiceInfo; [Console]::Out.WriteLine('VOICE|sapi|' + $v.Name + '|' + $v.Culture.Name + '|' + $v.Gender) } }
			} catch { $s = $null }
			[Console]::Out.WriteLine('READY'); [Console]::Out.Flush()
			while ($null -ne ($line = [Console]::In.ReadLine())) {
			  $p = $line.Split('|')
			  try {
			    $ssml = [IO.File]::ReadAllText($p[1], [Text.Encoding]::UTF8)
			    if ($p[0] -eq 'rt') {
			      if ($rtVoices.ContainsKey($p[3])) { $rt.Voice = $rtVoices[$p[3]] }
			      $stream = Await ($rt.SynthesizeSsmlToStreamAsync($ssml)) ([Windows.Media.SpeechSynthesis.SpeechSynthesisStream])
			      $size = [uint32]$stream.Size
			      $reader = New-Object Windows.Storage.Streams.DataReader($stream.GetInputStreamAt(0))
			      $null = Await ($reader.LoadAsync($size)) ([uint32])
			      $bytes = New-Object byte[] $size
			      $reader.ReadBytes($bytes)
			      [IO.File]::WriteAllBytes($p[2], $bytes)
			      $reader.Dispose(); $stream.Dispose()
			    } else {
			      $s.SetOutputToWaveFile($p[2], $f)
			      $s.SpeakSsml($ssml)
			      $s.SetOutputToNull()
			    }
			    [Console]::Out.WriteLine('OK')
			  } catch {
			    try { if ($s) { $s.SetOutputToNull() } } catch {}
			    [Console]::Out.WriteLine('ERR|' + ($_.Exception.Message -replace '[\\r\\n]+', ' '))
			  }
			  [Console]::Out.Flush()
			}
			""";
	private static final long START_SECONDS = 30;
	private static final long SPEAK_SECONDS = 20;

	private Process process;
	private Writer input;
	private final BlockingQueue<String> output = new LinkedBlockingQueue<>();
	private List<OsVoice> voices = List.of();
	/** Les voix qui passent par WinRT ; les autres, par System.Speech. */
	private Set<String> winrt = Set.of();
	private int counter;

	private WindowsSpeech() {
	}

	static WindowsSpeech start() throws IOException {
		WindowsSpeech speech = new WindowsSpeech();
		speech.launch();
		return speech;
	}

	/**
	 * Les lignes {@code VOICE|moteur|nom|culture|genre} du script : chaque voix, et vrai si elle passe par
	 * WinRT. Une même voix des deux moteurs (« Microsoft Hortense » et « Microsoft Hortense Desktop »)
	 * ne compte qu'une fois : la première, celle de WinRT.
	 */
	static Map<OsVoice, Boolean> parseVoices(List<String> lines) {
		Map<OsVoice, Boolean> out = new LinkedHashMap<>();
		Set<String> seen = new HashSet<>();
		for (String line : lines) {
			String[] parts = line.split("\\|");
			if (parts.length < 5 || !parts[0].equals("VOICE") || parts[2].isBlank()) {
				continue;
			}
			String name = parts[2].strip();
			if (!seen.add(name.replaceFirst("(?i)\\s+Desktop$", "").toLowerCase(Locale.ROOT))) {
				continue;
			}
			out.put(new OsVoice(name, parts[3].strip(), switch (parts[4].strip()) {
				case "Female" -> VoiceProfile.Gender.FEMALE;
				case "Male" -> VoiceProfile.Gender.MALE;
				default -> VoiceProfile.Gender.ANY;
			}), parts[1].equals("rt"));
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
		Map<OsVoice, Boolean> found = parseVoices(lines);
		voices = List.copyOf(found.keySet());
		winrt = new HashSet<>();
		found.forEach((voice, modern) -> {
			if (modern) {
				winrt.add(voice.name());
			}
		});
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
		return winrt.isEmpty() ? "Windows (System.Speech)" : "Windows (WinRT, System.Speech)";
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
			input.write((winrt.contains(voice.name()) ? "rt" : "sapi") + "|" + ssml.toAbsolutePath() + "|"
					+ wav.toAbsolutePath() + "|" + voice.name() + "\n");
			input.flush();
			String answer = next(SPEAK_SECONDS);
			if (!answer.equals("OK")) {
				throw new IOException("synthèse de Windows : " + answer);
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
