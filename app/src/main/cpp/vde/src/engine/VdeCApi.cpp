#include "vde/vde_c_api.h"
#include "engine/VintageDrumEngine.hpp"
#include <new>

struct vde_engine {
    vde::VintageDrumEngine impl;

    explicit vde_engine(float sr) noexcept : impl(sr) {}
};

extern "C" {

vde_engine_t* vde_create(float sample_rate_hz) {
    return new (std::nothrow) vde_engine(sample_rate_hz);
}

void vde_destroy(vde_engine_t* engine) {
    delete engine;
}

void vde_reset(vde_engine_t* engine) {
    if (engine != nullptr) {
        engine->impl.reset();
    }
}

int vde_set_sample_rate(vde_engine_t* engine, float sample_rate_hz) {
    if (engine == nullptr) return 0;
    return engine->impl.setSampleRate(sample_rate_hz) ? 1 : 0;
}

void vde_set_cpu_mode_budget(vde_engine_t* engine, int max_modes_per_voice) {
    if (engine != nullptr) {
        engine->impl.setCpuModeBudget(max_modes_per_voice);
    }
}

int vde_get_preset_count(void) {
    return vde::PresetRegistry::count();
}

const char* vde_get_preset_name(int preset_id) {
    if (preset_id < 0 || preset_id >= vde::PresetRegistry::count()) return nullptr;
    return vde::PresetRegistry::name(preset_id);
}

int vde_get_preset_machine(int preset_id) {
    if (preset_id < 0 || preset_id >= vde::PresetRegistry::count()) return -1;
    return static_cast<int>(vde::PresetRegistry::machine(preset_id));
}

int vde_get_preset_family(int preset_id) {
    if (preset_id < 0 || preset_id >= vde::PresetRegistry::count()) return -1;
    return static_cast<int>(vde::PresetRegistry::family(preset_id));
}

int vde_get_preset_choke_group(int preset_id) {
    if (preset_id < 0 || preset_id >= vde::PresetRegistry::count()) return -1;
    return static_cast<int>(vde::PresetRegistry::chokeGroup(preset_id));
}

void vde_set_mode(vde_engine_t* engine, vde_engine_mode_t mode) {
    if (engine != nullptr) {
        engine->impl.enqueueSetMode(mode == VDE_MODE_MODERN ? vde::EngineMode::Modern
                                                            : vde::EngineMode::Original);
    }
}

void vde_set_modern_style(vde_engine_t* engine, int style_id) {
    if (engine != nullptr && style_id >= 0 && style_id <= 6) {
        engine->impl.enqueueSetModernStyle(static_cast<vde::ModernStyle>(style_id));
    }
}

void vde_set_modern_param(vde_engine_t* engine, vde_modern_param_t param, float value) {
    const int p = static_cast<int>(param);
    if (engine != nullptr && p >= 0 && p < static_cast<int>(VDE_PARAM_COUNT)) {
        engine->impl.enqueueSetModernParam(p, value);
    }
}

void vde_trigger(vde_engine_t* engine, int preset_id, float velocity, float pan, uint32_t seed) {
    if (engine != nullptr) {
        engine->impl.enqueueTrigger(preset_id, velocity, pan, seed);
    }
}

void vde_choke_group(vde_engine_t* engine, int choke_group) {
    if (engine != nullptr && choke_group >= 0 && choke_group <= static_cast<int>(vde::ChokeGroup::SharedVoice7)) {
        engine->impl.enqueueChokeGroup(static_cast<vde::ChokeGroup>(choke_group));
    }
}

void vde_all_notes_off(vde_engine_t* engine) {
    if (engine != nullptr) {
        engine->impl.enqueueAllNotesOff();
    }
}

void vde_process_stereo(vde_engine_t* engine, float* out_left, float* out_right, size_t num_frames) {
    if (engine != nullptr) {
        engine->impl.processStereo(out_left, out_right, num_frames);
    }
}

int vde_get_active_voice_count(const vde_engine_t* engine) {
    if (engine == nullptr) return 0;
    return engine->impl.getActiveVoiceCount();
}

} // extern "C"
