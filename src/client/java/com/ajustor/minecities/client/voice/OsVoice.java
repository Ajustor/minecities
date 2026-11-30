package com.ajustor.minecities.client.voice;

/**
 * Une voix installée sur le système.
 *
 * @param name   son nom, tel que le moteur l'attend (« Microsoft Hortense Desktop », « Thomas », « fr »)
 * @param locale sa langue (« fr-FR », « en_US », « fr »)
 * @param gender femme, homme, ou inconnu ({@link VoiceProfile.Gender#ANY})
 */
public record OsVoice(String name, String locale, VoiceProfile.Gender gender) {
}
