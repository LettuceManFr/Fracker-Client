package com.fracker.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Plays assets/fracker/sounds/menu_music.ogg on the menus (title screen, world list, options...).
 * It fades in, loops, fades out when you join a world, and comes back when you return to the menu.
 * It follows Minecraft's own Music volume slider, times the Fracker volume in Settings.
 * To change the song, replace menu_music.ogg inside the mod (same name).
 */
final class MenuMusic {
    private static final SoundEvent EVENT =
            SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("fracker", "menu_music"));

    private static Track track;
    private static int vanillaCheck;

    private MenuMusic() {}

    /** The looping track. Fades itself in and out from tick(). */
    private static final class Track extends AbstractTickableSoundInstance {
        private float fade;
        private boolean fadingOut;

        Track() {
            super(EVENT, SoundSource.MUSIC, SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.volume = 0.0001f;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            float target = fadingOut ? 0f : 1f;
            float step = 0.04f; // about a one and a quarter second fade
            if (fade < target) fade = Math.min(target, fade + step);
            else if (fade > target) fade = Math.max(target, fade - step);
            this.volume = Math.max(0.0001f, fade * (float) Settings.d.musicVolume);
            if (fadingOut && fade <= 0f) this.stop();
        }

        void fadeOut() {
            fadingOut = true;
        }

        void keepPlaying() {
            fadingOut = false;
        }
    }

    static void tick(Minecraft mc) {
        if (track != null && track.isStopped()) track = null;
        boolean want = Settings.d.musicEnabled && mc.level == null && mc.player == null;
        if (want) {
            if (++vanillaCheck >= 10) {
                vanillaCheck = 0;
                silenceVanillaMenuMusic(mc);
            }
            if (track == null) {
                track = new Track();
                mc.getSoundManager().play(track);
            } else {
                track.keepPlaying();
            }
        } else if (track != null) {
            track.fadeOut();
        }
    }

    /** Stops the song right away (used by the Settings buttons). */
    static void stopNow(Minecraft mc) {
        if (track != null) {
            mc.getSoundManager().stop(track);
            track = null;
        }
    }

    /** Minecraft's own menu music is quieted so the two never overlap. Done by name so it cannot break the build. */
    private static void silenceVanillaMenuMusic(Minecraft mc) {
        try {
            Object mm = mc.getClass().getMethod("getMusicManager").invoke(mc);
            mm.getClass().getMethod("stopPlaying").invoke(mm);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // not available in this version: harmless
        }
    }
}
