// Procedural studio-grade Web Audio API ambient soundscape & tactile SFX
// Inspired by warm analog felt-piano + Brian Eno-style continuous generative pads.
// 100% original, zero external files, smooth constant-energy crossfades through stereo reverb.

// --- Tuning Constants (adjust these to change the mood & volume balance) ---
const MUSIC_MASTER_GAIN = 0.048;   // Overall background music level (0.02 = whisper, 0.06 = cozy)
const PAD_ROOT_GAIN = 0.06;        // Low bass hum voice level (kept subtle so it never drones)
const PAD_HARMONY_GAIN = 0.045;    // Upper warm pad voices level
const FELT_PIANO_GAIN = 0.16;      // Delicate felt-piano melody note level
const REVERB_WET_GAIN = 0.72;      // Acoustic room lushness (0.0 dry .. 1.0 full hall)
const CHORD_INTERVAL_MS = 11000;   // Milliseconds between seamless overlapping chord crossfades

// Meditative C-major-9 / F-Lydian harmonic wash (low, warm register)
const PAD_VOICINGS = [
  [130.81, 196.0, 246.94, 293.66], // Cmaj9  (C3, G3, B3, D4)
  [110.0, 164.81, 246.94, 261.63], // Am9    (A2, E3, B3, C4)
  [174.61, 220.0, 261.63, 329.63], // Fmaj7  (F3, A3, C4, E4)
  [146.83, 220.0, 261.63, 329.63], // Dm9    (D3, A3, C4, E4)
];

// Gentle pentatonic/major-9th felt-piano melody pool (middle-upper warm register)
const FELT_NOTES = [329.63, 392.0, 440.0, 493.88, 523.25, 587.33, 659.25];

function createWarmReverbImpulse(ctx, seconds = 3.8, decay = 2.6) {
  const length = Math.floor(ctx.sampleRate * seconds);
  const impulse = ctx.createBuffer(2, length, ctx.sampleRate);
  for (let ch = 0; ch < 2; ch++) {
    const data = impulse.getChannelData(ch);
    let lp = 0;
    for (let i = 0; i < length; i++) {
      const t = i / length;
      const env = Math.pow(1 - t, decay);
      // Softly low-pass the impulse noise for a warm wooden-room tail
      const white = Math.random() * 2 - 1;
      lp = lp * 0.72 + white * 0.28;
      data[i] = lp * env;
    }
  }
  return impulse;
}

export class SoundEngine {
  constructor() {
    this.enabled = true;
    this.ctx = null;
    this.musicMaster = null;
    this.reverbInput = null;
    this.musicStarted = false;
    this.chordIndex = 0;
    this.chordTimer = null;
    this.melodyTimer = null;
    this.lastNoteIdx = -1;

    document.addEventListener("visibilitychange", () => {
      if (!this.ctx || !this.musicMaster || !this.enabled) return;
      const now = this.ctx.currentTime;
      this.musicMaster.gain.cancelScheduledValues(now);
      this.musicMaster.gain.setTargetAtTime(
        document.hidden ? 0.0001 : MUSIC_MASTER_GAIN,
        now,
        0.5
      );
    });
  }

  ensureContext() {
    if (!this.ctx) {
      const AudioCtx = window.AudioContext || window.webkitAudioContext;
      if (AudioCtx) {
        this.ctx = new AudioCtx();
      }
    }
    if (this.ctx && this.ctx.state === "suspended") {
      this.ctx.resume().catch(() => {});
    }
    return this.ctx;
  }

  unlockAndStartAmbient() {
    if (!this.enabled) return;
    const ctx = this.ensureContext();
    if (!ctx) return;
    if (!this.musicStarted) {
      this.startAmbientMusic();
    } else if (this.musicMaster) {
      const now = ctx.currentTime;
      this.musicMaster.gain.cancelScheduledValues(now);
      this.musicMaster.gain.setTargetAtTime(MUSIC_MASTER_GAIN, now, 0.6);
    }
  }

  startAmbientMusic() {
    const ctx = this.ensureContext();
    if (!ctx || this.musicStarted) return;
    this.musicStarted = true;

    // Gentle high-pass filter trims sub-bass rumble so the pad stays airy and never hums
    const rumbleCut = ctx.createBiquadFilter();
    rumbleCut.type = "highpass";
    rumbleCut.frequency.value = 145;

    // Master output bus for calm music
    this.musicMaster = ctx.createGain();
    this.musicMaster.gain.setValueAtTime(0.0001, ctx.currentTime);
    this.musicMaster.gain.linearRampToValueAtTime(MUSIC_MASTER_GAIN, ctx.currentTime + 3.0);
    this.musicMaster.connect(rumbleCut);
    rumbleCut.connect(ctx.destination);

    // Warm stereo convolution reverb (gives an enveloping, soothing acoustic room feel)
    const convolver = ctx.createConvolver();
    convolver.buffer = createWarmReverbImpulse(ctx, 4.0, 2.8);

    const wetGain = ctx.createGain();
    wetGain.gain.value = REVERB_WET_GAIN;

    const dryGain = ctx.createGain();
    dryGain.gain.value = 0.38;

    this.reverbInput = ctx.createBiquadFilter();
    this.reverbInput.type = "lowpass";
    this.reverbInput.frequency.value = 1100;

    this.reverbInput.connect(dryGain);
    this.reverbInput.connect(convolver);
    convolver.connect(wetGain);
    dryGain.connect(this.musicMaster);
    wetGain.connect(this.musicMaster);

    // Subtle stereo tape echo for felt-piano notes
    this.delayNode = ctx.createDelay(1.2);
    this.delayNode.delayTime.value = 0.48;
    const delayFeedback = ctx.createGain();
    delayFeedback.gain.value = 0.28;
    const delayFilter = ctx.createBiquadFilter();
    delayFilter.type = "lowpass";
    delayFilter.frequency.value = 780;

    this.delayNode.connect(delayFilter);
    delayFilter.connect(delayFeedback);
    delayFeedback.connect(this.delayNode);
    delayFilter.connect(convolver);

    // Continuous overlapping pad voices (11s interval, 17s total voice life = 6s seamless overlap!)
    this.playPadVoicing();
    this.chordTimer = window.setInterval(() => {
      if (this.enabled && !document.hidden) {
        this.playPadVoicing();
      }
    }, CHORD_INTERVAL_MS);

    // Unhurried, sparse felt-piano motif
    this.scheduleNextFeltNote(2400);
  }

  playPadVoicing() {
    if (!this.ctx || !this.reverbInput) return;
    const ctx = this.ctx;
    const now = ctx.currentTime;
    const notes = PAD_VOICINGS[this.chordIndex % PAD_VOICINGS.length];
    this.chordIndex += 1;

    // Dedicated warm low-pass per chord so it stays velvety and never harsh
    const padFilter = ctx.createBiquadFilter();
    padFilter.type = "lowpass";
    padFilter.frequency.value = 380;
    padFilter.Q.value = 0.5;
    padFilter.connect(this.reverbInput);

    notes.forEach((freq, i) => {
      // Paired slightly detuned sine oscillators create a lush, steady stereo chorus without volume pumping
      [-0.0018, 0.0018].forEach((detune, pairIdx) => {
        const osc = ctx.createOscillator();
        const panner = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
        const gain = ctx.createGain();

        osc.type = "sine";
        osc.frequency.setValueAtTime(freq * (1 + detune), now);

        const targetLevel = i === 0 ? PAD_ROOT_GAIN : PAD_HARMONY_GAIN;
        // Long 5s smooth fade-in, steady 6s sustain, long 6s fade-out -> constant energy across chord changes!
        gain.gain.setValueAtTime(0.0001, now);
        gain.gain.linearRampToValueAtTime(targetLevel, now + 5.0);
        gain.gain.setValueAtTime(targetLevel, now + 11.0);
        gain.gain.linearRampToValueAtTime(0.0001, now + 17.0);

        osc.connect(gain);
        if (panner) {
          panner.pan.value = pairIdx === 0 ? -0.35 : 0.35;
          gain.connect(panner);
          panner.connect(padFilter);
        } else {
          gain.connect(padFilter);
        }

        osc.start(now);
        osc.stop(now + 17.2);
      });
    });
  }

  scheduleNextFeltNote(initialDelay = null) {
    const delay = initialDelay ?? (3200 + Math.random() * 4200);
    this.melodyTimer = window.setTimeout(() => {
      if (this.enabled && !document.hidden && this.ctx && this.reverbInput) {
        this.playFeltPianoNote();
      }
      this.scheduleNextFeltNote();
    }, delay);
  }

  // Soft felt-piano hammer tone (fundamental + gentle 2nd harmonic + warm filter envelope)
  playFeltPianoNote() {
    const ctx = this.ctx;
    if (!ctx || !this.reverbInput) return;
    const now = ctx.currentTime;

    // Pick a nearby note for gentle stepwise melodic movement
    let idx = Math.floor(Math.random() * FELT_NOTES.length);
    if (idx === this.lastNoteIdx) {
      idx = (idx + 1) % FELT_NOTES.length;
    }
    this.lastNoteIdx = idx;
    const freq = FELT_NOTES[idx];

    const voiceFilter = ctx.createBiquadFilter();
    voiceFilter.type = "lowpass";
    voiceFilter.frequency.setValueAtTime(980, now);
    voiceFilter.frequency.exponentialRampToValueAtTime(340, now + 2.6);

    const panner = ctx.createStereoPanner ? ctx.createStereoPanner() : null;
    if (panner) {
      panner.pan.value = (idx / (FELT_NOTES.length - 1) - 0.5) * 0.65;
      voiceFilter.connect(panner);
      panner.connect(this.reverbInput);
      panner.connect(this.delayNode);
    } else {
      voiceFilter.connect(this.reverbInput);
      voiceFilter.connect(this.delayNode);
    }

    // Fundamental + soft octave overtone
    [
      { mult: 1.0, peak: FELT_PIANO_GAIN, tail: 3.4 },
      { mult: 2.0, peak: FELT_PIANO_GAIN * 0.22, tail: 1.3 },
    ].forEach(({ mult, peak, tail }) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "sine";
      osc.frequency.setValueAtTime(freq * mult, now);

      gain.gain.setValueAtTime(0.0001, now);
      gain.gain.linearRampToValueAtTime(peak, now + 0.045);
      gain.gain.exponentialRampToValueAtTime(0.0001, now + tail);

      osc.connect(gain);
      gain.connect(voiceFilter);
      osc.start(now);
      osc.stop(now + tail + 0.1);
    });
  }

  setEnabled(on) {
    this.enabled = Boolean(on);
    const ctx = this.ensureContext();
    if (!ctx) return;

    if (this.enabled) {
      if (!this.musicStarted) {
        this.startAmbientMusic();
      } else if (this.musicMaster) {
        const now = ctx.currentTime;
        this.musicMaster.gain.cancelScheduledValues(now);
        this.musicMaster.gain.setTargetAtTime(MUSIC_MASTER_GAIN, now, 0.45);
      }
      this.playTap();
    } else if (this.musicMaster) {
      const now = ctx.currentTime;
      this.musicMaster.gain.cancelScheduledValues(now);
      this.musicMaster.gain.setTargetAtTime(0.0001, now, 0.25);
    }
  }

  // Soft tactile matte tap when clicking a phone hotspot
  playTap() {
    if (!this.enabled) return;
    const ctx = this.ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = "triangle";
    osc.frequency.setValueAtTime(480, now);
    osc.frequency.exponentialRampToValueAtTime(180, now + 0.042);

    gain.gain.setValueAtTime(0.06, now);
    gain.gain.exponentialRampToValueAtTime(0.001, now + 0.052);

    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now);
    osc.stop(now + 0.055);
  }

  // Subtle upward packet chime when starting 3D sync
  playSyncStart() {
    if (!this.enabled) return;
    const ctx = this.ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime;
    [392.0, 493.88, 587.33].forEach((freq, i) => {
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "sine";
      osc.frequency.setValueAtTime(freq, now + i * 0.06);
      gain.gain.setValueAtTime(0.001, now + i * 0.06);
      gain.gain.linearRampToValueAtTime(0.036, now + i * 0.06 + 0.025);
      gain.gain.exponentialRampToValueAtTime(0.001, now + i * 0.06 + 0.28);
      osc.connect(gain);
      gain.connect(this.reverbInput || ctx.destination);
      osc.start(now + i * 0.06);
      osc.stop(now + i * 0.06 + 0.3);
    });
  }

  // Soft filtered paper-tick shimmer when TRMNL e-paper refreshes
  playEpaperRefresh() {
    if (!this.enabled) return;
    const ctx = this.ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime;
    const bufferSize = Math.floor(ctx.sampleRate * 0.26);
    const buffer = ctx.createBuffer(1, bufferSize, ctx.sampleRate);
    const data = buffer.getChannelData(0);
    for (let i = 0; i < bufferSize; i++) {
      data[i] = (Math.random() * 2 - 1) * Math.exp(-i / (bufferSize * 0.45));
    }

    const noise = ctx.createBufferSource();
    noise.buffer = buffer;

    const filter = ctx.createBiquadFilter();
    filter.type = "bandpass";
    filter.frequency.setValueAtTime(1200, now);
    filter.frequency.linearRampToValueAtTime(2100, now + 0.24);
    filter.Q.value = 2.8;

    const gain = ctx.createGain();
    gain.gain.setValueAtTime(0.038, now);
    gain.gain.exponentialRampToValueAtTime(0.001, now + 0.25);

    noise.connect(filter);
    filter.connect(gain);
    gain.connect(ctx.destination);
    noise.start(now);

    const osc = ctx.createOscillator();
    const oGain = ctx.createGain();
    osc.type = "sine";
    osc.frequency.setValueAtTime(523.25, now + 0.24);
    oGain.gain.setValueAtTime(0.03, now + 0.24);
    oGain.gain.exponentialRampToValueAtTime(0.001, now + 0.65);
    osc.connect(oGain);
    oGain.connect(this.reverbInput || ctx.destination);
    osc.start(now + 0.24);
    osc.stop(now + 0.68);
  }

  // Crisp mechanical snap for Privacy X-Ray toggle
  playXrayToggle(opening) {
    if (!this.enabled) return;
    const ctx = this.ensureContext();
    if (!ctx) return;

    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.type = "sine";
    osc.frequency.setValueAtTime(opening ? 260 : 440, now);
    osc.frequency.exponentialRampToValueAtTime(opening ? 480 : 220, now + 0.11);
    gain.gain.setValueAtTime(0.048, now);
    gain.gain.exponentialRampToValueAtTime(0.001, now + 0.13);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start(now);
    osc.stop(now + 0.14);
  }
}
