#ifndef VDE_C_API_H
#define VDE_C_API_H

#include <stdint.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct vde_engine vde_engine_t;

typedef enum vde_machine_id {
    VDE_MACHINE_DMX  = 0,
    VDE_MACHINE_LM2  = 1,
    VDE_MACHINE_R100 = 2,
    VDE_MACHINE_TR707 = 3,
    VDE_MACHINE_TR727 = 4
} vde_machine_id_t;

typedef enum vde_engine_mode {
    VDE_MODE_ORIGINAL = 0,
    VDE_MODE_MODERN   = 1
} vde_engine_mode_t;

typedef enum vde_modern_param {
    VDE_PARAM_PITCH_SEMITONES   = 0,  /* [-48.0, +48.0] */
    VDE_PARAM_ATTACK_MS         = 1,  /* [0.0, 200.0] */
    VDE_PARAM_DECAY_SCALE       = 2,  /* [0.05, 6.0] */
    VDE_PARAM_SUSTAIN_LEVEL     = 3,  /* [0.0, 1.0] */
    VDE_PARAM_RELEASE_MS        = 4,  /* [1.0, 2000.0] */
    VDE_PARAM_PITCH_ENV_SEMITONES = 5,/* [-48.0, +48.0] */
    VDE_PARAM_TRANSIENT_SHAPER  = 6,  /* [-1.0, +1.0] */
    VDE_PARAM_NOISE_LEVEL       = 7,  /* [0.0, 2.0] */
    VDE_PARAM_MODAL_BALANCE     = 8,  /* [0.0, 2.0] */
    VDE_PARAM_HARMONIC_BALANCE  = 9,  /* [0.0, 2.0] */
    VDE_PARAM_FM_AMOUNT         = 10, /* [0.0, 2.0] */
    VDE_PARAM_RESONANCE         = 11, /* [0.0, 1.0] */
    VDE_PARAM_DAMPING           = 12, /* [0.0, 1.0] */
    VDE_PARAM_SATURATION        = 13, /* [0.0, 1.0] */
    VDE_PARAM_SOFT_CLIP         = 14, /* [0.0, 1.0] */
    VDE_PARAM_HARD_CLIP         = 15, /* [0.0, 1.0] */
    VDE_PARAM_BIT_DEPTH         = 16, /* [4.0, 24.0], 0 = machine default */
    VDE_PARAM_CLOCK_HZ          = 17, /* [2000.0, 96000.0], 0 = machine default */
    VDE_PARAM_REVERSE           = 18, /* 0.0 or 1.0 */
    VDE_PARAM_PAN               = 19, /* [-1.0, +1.0] */
    VDE_PARAM_STEREO_WIDTH      = 20, /* [0.0, 1.0] */
    VDE_PARAM_VELOCITY_SENS     = 21, /* [0.0, 1.0] */
    VDE_PARAM_GLIDE_MS          = 22, /* [0.0, 250.0] */
    VDE_PARAM_MORPH_AMOUNT      = 23, /* [0.0, 1.0] */
    VDE_PARAM_MORPH_TARGET_ID   = 24, /* preset index or -1 */
    VDE_PARAM_LAYER_MIX         = 25, /* [0.0, 1.0] */
    VDE_PARAM_LAYER_PRESET_ID   = 26, /* preset index or -1 */
    VDE_PARAM_BYPASS_ELECTRONICS = 27,/* 0.0 or 1.0 (calibration mode) */
    VDE_PARAM_COUNT             = 28
} vde_modern_param_t;

/* Lifecycle (non-realtime thread) */
vde_engine_t* vde_create(float sample_rate_hz);
void          vde_destroy(vde_engine_t* engine);
void          vde_reset(vde_engine_t* engine);
int           vde_set_sample_rate(vde_engine_t* engine, float sample_rate_hz);
void          vde_set_cpu_mode_budget(vde_engine_t* engine, int max_modes_per_voice);

/* Preset inspection */
int           vde_get_preset_count(void);
const char*   vde_get_preset_name(int preset_id);
int           vde_get_preset_machine(int preset_id);
int           vde_get_preset_family(int preset_id);
int           vde_get_preset_choke_group(int preset_id);

/* Lock-free control (SPSC: safe from a single UI / MIDI producer thread).
 * Note: VDE_PARAM_REVERSE is for offline / pre-render usage (not hard-RT callbacks). */
void          vde_set_mode(vde_engine_t* engine, vde_engine_mode_t mode);
void          vde_set_modern_style(vde_engine_t* engine, int style_id);
void          vde_set_modern_param(vde_engine_t* engine, vde_modern_param_t param, float value);
void          vde_trigger(vde_engine_t* engine, int preset_id, float velocity, float pan, uint32_t seed);
void          vde_choke_group(vde_engine_t* engine, int choke_group);
void          vde_all_notes_off(vde_engine_t* engine);

/* Real-time audio callback (0 alloc, 0 mutex, 0 exception) */
void          vde_process_stereo(vde_engine_t* engine, float* out_left, float* out_right, size_t num_frames);
int           vde_get_active_voice_count(const vde_engine_t* engine);

#ifdef __cplusplus
}
#endif

#endif /* VDE_C_API_H */
