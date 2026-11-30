package com.ajustor.minecities.client.voice;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Le choix d'une voix du système pour la langue où s'affiche la bulle : d'abord celles de la langue et
 * du pays exacts (fr-FR), sinon de la même langue (fr-CA) ; aucune voix d'une autre langue, qui lirait
 * le français avec l'accent anglais. Parmi elles, le genre voulu s'il y en a, puis une voix tirée du
 * citoyen, pour que tous ne parlent pas pareil. N'utilise pas Minecraft : se teste seul.
 */
public final class VoicePicker {
	private VoicePicker() {
	}

	/** « fr_fr », « fr-FR », « fr_FR » : « fr-fr ». */
	public static String normalize(String locale) {
		return locale == null ? "" : locale.trim().replace('_', '-').toLowerCase(Locale.ROOT);
	}

	private static String language(String locale) {
		String normalized = normalize(locale);
		int dash = normalized.indexOf('-');
		return dash < 0 ? normalized : normalized.substring(0, dash);
	}

	/** La voix de ce citoyen dans cette langue, ou {@code null} si le système n'en a aucune. */
	public static OsVoice pick(List<OsVoice> voices, String locale, VoiceProfile profile) {
		String wanted = normalize(locale);
		List<OsVoice> exact = voices.stream().filter(v -> normalize(v.locale()).equals(wanted)).toList();
		List<OsVoice> candidates = !exact.isEmpty() ? exact
				: voices.stream().filter(v -> language(v.locale()).equals(language(wanted))).toList();
		if (candidates.isEmpty() || wanted.isEmpty()) {
			return null;
		}
		if (profile.gender() != VoiceProfile.Gender.ANY) {
			List<OsVoice> gendered = candidates.stream().filter(v -> v.gender() == profile.gender()).toList();
			if (!gendered.isEmpty()) {
				candidates = gendered;
			}
		}
		List<OsVoice> sorted = candidates.stream().sorted(Comparator.comparing(OsVoice::name)).toList();
		return sorted.get((int) Math.floorMod(profile.seed(), (long) sorted.size()));
	}
}
