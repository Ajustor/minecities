package com.ajustor.minecities.client.voice;

/**
 * Le texte d'une bulle, prêt à être lu : sans codes de couleur, sans blancs en trop, coupé à
 * {@value #MAX_LENGTH} caractères (à la fin d'une phrase si possible, sinon entre deux mots). Et le SSML
 * qu'on donne au moteur de Windows, le texte échappé. N'utilise pas Minecraft : se teste seul.
 */
public final class SpeechText {
	/** Au-delà, on ne lit que le début : une bulle n'est pas une lettre. */
	public static final int MAX_LENGTH = 120;

	private SpeechText() {
	}

	/** Le texte à lire, ou une chaîne vide s'il n'y a rien à dire. */
	public static String clean(String text) {
		if (text == null) {
			return "";
		}
		String plain = text.replaceAll("§.", "").replaceAll("[\\p{Cntrl}\\s]+", " ").strip();
		if (plain.length() <= MAX_LENGTH) {
			return plain;
		}
		String head = plain.substring(0, MAX_LENGTH);
		int sentence = Math.max(head.lastIndexOf(". "), Math.max(head.lastIndexOf("! "), head.lastIndexOf("? ")));
		if (sentence >= MAX_LENGTH / 3) {
			return head.substring(0, sentence + 1);
		}
		int space = head.lastIndexOf(' ');
		return (space > 0 ? head.substring(0, space) : head).replaceAll("[\\s,;:«(—-]+$", "");
	}

	/** Le texte tel qu'il peut figurer dans du XML. */
	public static String escapeXml(String text) {
		StringBuilder out = new StringBuilder(text.length() + 16);
		text.codePoints().forEach(c -> {
			switch (c) {
				case '&' -> out.append("&amp;");
				case '<' -> out.append("&lt;");
				case '>' -> out.append("&gt;");
				case '"' -> out.append("&quot;");
				case '\'' -> out.append("&apos;");
				default -> {
					// Les caractères interdits en XML 1.0 (contrôles) disparaissent.
					if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') {
						out.appendCodePoint(c);
					}
				}
			}
		});
		return out.toString();
	}

	/** « +12% », « -5% », « +0% » : un écart relatif de SSML. */
	static String percent(int value) {
		return (value < 0 ? "-" : "+") + Math.abs(value) + "%";
	}

	/** Le document SSML : la voix choisie, sa hauteur et son débit, le texte échappé. */
	public static String ssml(String text, OsVoice voice, VoiceProfile profile) {
		return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
				+ "<speak version=\"1.0\" xmlns=\"http://www.w3.org/2001/10/synthesis\" xml:lang=\""
				+ escapeXml(voice.locale()) + "\">"
				+ "<voice name=\"" + escapeXml(voice.name()) + "\">"
				+ "<prosody pitch=\"" + percent(profile.pitch()) + "\" rate=\"" + percent(profile.rate()) + "\">"
				+ escapeXml(text)
				+ "</prosody></voice></speak>";
	}
}
