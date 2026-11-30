package com.ajustor.minecities.client.voice;

import net.minecraft.world.entity.Entity;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;
import org.lwjgl.system.MemoryUtil;

import java.nio.ShortBuffer;

/**
 * Une réplique jouée dans l'espace, à la place du citoyen, par OpenAL directement : le moteur de son du
 * jeu ne joue que les sons de ses ressources. On se sert du contexte qu'il a ouvert (l'auditeur y est
 * déjà placé à chaque image) et on atténue comme lui un son d'entité : linéaire, muet à 16 blocs. Tout
 * se fait sur le fil du jeu.
 */
final class VoicePlayer {
	/** Comme les sons d'entités du jeu : plus rien au-delà. */
	private static final float MAX_DISTANCE = 16;

	private final long context;
	private final int source;
	private final int buffer;

	private VoicePlayer(long context, int source, int buffer) {
		this.context = context;
		this.source = source;
		this.buffer = buffer;
	}

	/** Joue ce son à la place de ce citoyen ; {@code null} si le son du jeu n'est pas prêt. */
	static VoicePlayer play(WavFile.Pcm pcm, Entity speaker, float gain) {
		long context = ALC10.alcGetCurrentContext();
		if (context == 0 || pcm.samples().length == 0) {
			return null;
		}
		AL10.alGetError();
		int buffer = AL10.alGenBuffers();
		if (AL10.alGetError() != AL10.AL_NO_ERROR) {
			return null;
		}
		ShortBuffer data = MemoryUtil.memAllocShort(pcm.samples().length);
		try {
			data.put(pcm.samples()).flip();
			AL10.alBufferData(buffer, AL10.AL_FORMAT_MONO16, data, pcm.sampleRate());
		} finally {
			MemoryUtil.memFree(data);
		}
		int source = AL10.alGenSources();
		if (AL10.alGetError() != AL10.AL_NO_ERROR) {
			// Plus de source libre (le jeu les prend toutes) : on se tait.
			AL10.alDeleteBuffers(buffer);
			return null;
		}
		VoicePlayer player = new VoicePlayer(context, source, buffer);
		AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
		AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_FALSE);
		AL10.alSourcei(source, AL10.AL_DISTANCE_MODEL, AL11.AL_LINEAR_DISTANCE);
		AL10.alSourcef(source, AL10.AL_MAX_DISTANCE, MAX_DISTANCE);
		AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 1);
		AL10.alSourcef(source, AL10.AL_REFERENCE_DISTANCE, 0);
		player.follow(speaker, gain, false);
		AL10.alSourcePlay(source);
		if (AL10.alGetError() != AL10.AL_NO_ERROR) {
			player.release();
			return null;
		}
		return player;
	}

	/**
	 * Suit le citoyen (s'il est encore là), règle le volume, se met en pause avec le jeu. Faux quand la
	 * réplique est finie, ou que le son du jeu a été rechargé (le contexte n'est plus le même).
	 */
	boolean follow(Entity speaker, float gain, boolean paused) {
		if (ALC10.alcGetCurrentContext() != context) {
			return false;
		}
		if (speaker != null) {
			AL10.alSource3f(source, AL10.AL_POSITION, (float) speaker.getX(), (float) speaker.getEyeY(), (float) speaker.getZ());
		}
		AL10.alSourcef(source, AL10.AL_GAIN, Math.max(0, gain));
		int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
		if (paused && state == AL10.AL_PLAYING) {
			AL10.alSourcePause(source);
		} else if (!paused && state == AL10.AL_PAUSED) {
			AL10.alSourcePlay(source);
		}
		return state != AL10.AL_STOPPED;
	}

	/** Arrête et rend la source et le tampon (rien si le contexte a changé : ils sont partis avec). */
	void release() {
		if (ALC10.alcGetCurrentContext() != context) {
			return;
		}
		AL10.alSourceStop(source);
		AL10.alDeleteSources(source);
		AL10.alDeleteBuffers(buffer);
	}
}
