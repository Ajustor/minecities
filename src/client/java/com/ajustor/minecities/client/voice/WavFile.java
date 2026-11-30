package com.ajustor.minecities.client.voice;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * La lecture d'un fichier WAV (PCM 8 ou 16 bits, mono ou stéréo) en échantillons mono 16 bits, ce
 * qu'OpenAL sait placer dans l'espace. N'utilise pas Minecraft : se teste seul.
 */
public final class WavFile {
	private static final int PCM = 1;
	private static final int EXTENSIBLE = 0xFFFE;

	private WavFile() {
	}

	/** Le son lu : des échantillons mono 16 bits, et leur fréquence. */
	public record Pcm(short[] samples, int sampleRate) {
		/** Sa durée, en millisecondes. */
		public long millis() {
			return sampleRate == 0 ? 0 : samples.length * 1000L / sampleRate;
		}
	}

	public static Pcm read(byte[] bytes) throws IOException {
		ByteBuffer in = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
		if (bytes.length < 12 || in.getInt(0) != 0x46464952 /* RIFF */ || in.getInt(8) != 0x45564157 /* WAVE */) {
			throw new IOException("pas un fichier WAV");
		}
		int channels = 0;
		int sampleRate = 0;
		int bits = 0;
		int format = 0;
		int position = 12;
		while (position + 8 <= bytes.length) {
			int id = in.getInt(position);
			long size = Integer.toUnsignedLong(in.getInt(position + 4));
			int start = position + 8;
			if (id == 0x20746d66 /* "fmt " */) {
				if (size < 16 || start + 16 > bytes.length) {
					throw new IOException("bloc fmt trop court");
				}
				format = Short.toUnsignedInt(in.getShort(start));
				channels = Short.toUnsignedInt(in.getShort(start + 2));
				sampleRate = in.getInt(start + 4);
				bits = Short.toUnsignedInt(in.getShort(start + 14));
				if (format == EXTENSIBLE && size >= 26) {
					// Le vrai format est dans le sous-type (son premier mot).
					format = Short.toUnsignedInt(in.getShort(start + 24));
				}
			} else if (id == 0x61746164 /* "data" */) {
				if (format != PCM || (bits != 8 && bits != 16) || channels < 1 || sampleRate <= 0) {
					throw new IOException("format WAV non pris en charge : " + format + ", " + bits + " bits, "
							+ channels + " voie(s)");
				}
				// Un moteur qui écrit en flux laisse parfois la taille à 0 ou au maximum : jusqu'au bout.
				int end = size == 0 || start + size > bytes.length ? bytes.length : (int) (start + size);
				return new Pcm(mono(in, start, end, channels, bits), sampleRate);
			}
			// Les blocs ont une taille paire : un octet de bourrage après une taille impaire.
			position = (int) Math.min(Integer.MAX_VALUE, start + size + (size & 1));
		}
		throw new IOException("pas de bloc data");
	}

	private static short[] mono(ByteBuffer in, int start, int end, int channels, int bits) {
		int frameSize = channels * bits / 8;
		int frames = (end - start) / frameSize;
		short[] out = new short[frames];
		for (int f = 0; f < frames; f++) {
			int sum = 0;
			for (int c = 0; c < channels; c++) {
				int at = start + f * frameSize + c * bits / 8;
				sum += bits == 16 ? in.getShort(at) : ((in.get(at) & 0xFF) - 128) << 8;
			}
			out[f] = (short) (sum / channels);
		}
		return out;
	}
}
