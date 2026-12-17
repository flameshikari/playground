// SPDX-License-Identifier: GPL-2.0-or-later
RGB_MATRIX_EFFECT(DIGITAL_RAIN_RELEASE)
RGB_MATRIX_EFFECT(FIRE_BURST)

#ifdef RGB_MATRIX_CUSTOM_EFFECT_IMPLS
#include "analog_matrix.h"
#include "radio_lighting.h"

// Distances are symmetric. Store one half of the matrix and omit its zero diagonal.
static uint8_t distances[RGB_MATRIX_LED_COUNT * (RGB_MATRIX_LED_COUNT - 1) / 2];

void init_led_distances(void) {
    unsigned index = 0;
    for (unsigned a = 1; a < RGB_MATRIX_LED_COUNT; a++) {
        for (unsigned b = 0; b < a; b++) {
            int dx = g_led_config.point[a].x - g_led_config.point[b].x;
            int dy = g_led_config.point[a].y - g_led_config.point[b].y;
            distances[index++] = sqrt16(dx * dx + dy * dy);
        }
    }
}

static uint8_t led_distance(uint8_t a, uint8_t b) {
    if (a == b) return 0;
    unsigned hi = MAX(a, b), lo = MIN(a, b);
    return distances[hi * (hi - 1) / 2 + lo];
}

// Use a bounded time scale so speed zero still produces a visible animation.
static uint32_t motion_age(uint32_t ms) {
    return ms * (64u + rgb_matrix_config.speed) / 192u;
}

static uint8_t travel_by_led[RGB_MATRIX_LED_COUNT];
static uint8_t peak_by_led[RGB_MATRIX_LED_COUNT];
typedef struct {
    uint8_t led;
    uint8_t peak;
    uint32_t started;
} release_wave_t;
static release_wave_t waves[8];
static uint8_t next_wave;

static void sample_travel(void) {
    for (uint8_t row = 0; row < MATRIX_ROWS; row++) {
        for (uint8_t col = 0; col < MATRIX_COLS; col++) {
            uint8_t led = g_led_config.matrix_co[row][col];
            if (led == NO_LED) continue;
            uint16_t travel = analog_matrix_get_travel(row, col);
            uint8_t level = MIN(255u, travel * 255u / (FULL_TRAVEL_UNIT * TRAVEL_SCALE));
            travel_by_led[led] = level;
            // Hysteresis avoids launching rings from sensor noise near rest.
            if (level > peak_by_led[led]) peak_by_led[led] = level;
            if (level <= 4 && peak_by_led[led] >= 16) {
                waves[next_wave] = (release_wave_t){led, peak_by_led[led], timer_read32()};
                next_wave = (next_wave + 1) % ARRAY_SIZE(waves);
                peak_by_led[led] = 0;
            }
        }
    }
}

void release_wave_task(void) {
    static uint8_t previous_mode;
    static uint32_t sampled;
    uint8_t mode = rgb_matrix_get_mode();
    if (!rgb_matrix_is_enabled() || (mode != RGB_MATRIX_CUSTOM_FIRE_BURST && mode != RGB_MATRIX_CUSTOM_DIGITAL_RAIN_RELEASE)) {
        previous_mode = 0;
        return;
    }
    if (previous_mode != mode) {
        memset(peak_by_led, 0, sizeof(peak_by_led));
        memset(waves, 0, sizeof(waves));
        previous_mode = mode;
    } else if (timer_elapsed32(sampled) < 3) {
        return;
    }
    sampled = timer_read32();
    sample_travel();
}

static uint8_t release_intensity(uint8_t i) {
    uint8_t light = travel_by_led[i];
    for (uint8_t j = 0; j < ARRAY_SIZE(waves); j++) {
        release_wave_t wave = waves[j];
        if (!wave.peak) continue;
        uint32_t elapsed = timer_elapsed32(wave.started);
        if (elapsed >= 3000) continue;
        int radius = motion_age(elapsed) / 3;
        int limit = 12 + scale8(wave.peak, 230);
        if (radius >= limit) continue;
        int gap = abs(led_distance(i, wave.led) - radius);
        if (gap < 14) {
            uint8_t strength = (14 - gap) * 255 * (limit - radius) / (14 * limit);
            light = MAX(light, strength);
        }
    }
    return light;
}

static uint8_t pressure_cluster[RGB_MATRIX_LED_COUNT];

static void update_pressure_cluster(void) {
    memset(pressure_cluster, 0, sizeof(pressure_cluster));
    for (uint8_t source = 0; source < RGB_MATRIX_LED_COUNT; source++) {
        uint8_t depth = travel_by_led[source];
        if (depth <= 4) continue;
        for (uint8_t led = 0; led < RGB_MATRIX_LED_COUNT; led++) {
            // Multiwide's spatial falloff, with sensor travel driving the peak.
            int glow = depth - 5 * led_distance(source, led);
            if (glow > pressure_cluster[led]) pressure_cluster[led] = glow;
        }
    }
}

static uint8_t rain_wave_intensity(uint8_t led, uint8_t rain) {
    uint8_t wave = release_intensity(led);
    uint8_t overlay = scale8(rgb_matrix_config.hsv.v, MAX(pressure_cluster[led], wave));
    return MAX(rain, overlay);
}

static bool DIGITAL_RAIN_RELEASE(effect_params_t *params) {
    if (!params->iter) update_pressure_cluster();
    return render_digital_rain(params, rain_wave_intensity);
}


// Start each LED yellow as the front reaches it, then cool through orange and red.
// A faint grey tail lasts a little longer than the flame.
static rgb_t fire_color(uint8_t led, uint32_t now) {
    rgb_t color = {.r = pressure_cluster[led]};
    for (uint8_t j = 0; j < ARRAY_SIZE(waves); j++) {
        const release_wave_t wave = waves[j];
        uint32_t elapsed = now - wave.started;
        if (!wave.peak || elapsed >= 3000) continue;

        int dist = led_distance(led, wave.led);
        int limit = 30 + scale8(wave.peak, 215);
        if (dist >= limit) continue;

        int age = (int)motion_age(elapsed) - 2 * dist;
        if (age < 0 || age >= 460) continue;
        int energy = (100 + scale8(wave.peak, 155)) * (limit - dist) / limit;
        if (age < 180) {
            uint8_t red = energy * (180 - age) / 180;
            uint8_t green = red * MAX(0, 100 - age) / 100;
            color.r = MAX(color.r, red);
            color.g = MAX(color.g, green);
        } else {
            // Offset the dim afterglow by LED so the smoke has some texture.
            uint8_t haze = (energy * (460 - age) / 280) * (12 + sin8(led * 29 + age / 3) / 20) / 255;
            color.r = MAX(color.r, haze);
            color.g = MAX(color.g, haze);
            color.b = MAX(color.b, haze);
        }
    }
    return color;
}

static bool FIRE_BURST(effect_params_t *params) {
    if (!params->iter) update_pressure_cluster();
    RGB_MATRIX_USE_LIMITS(led_min, led_max);
    uint8_t brightness = rgb_matrix_config.hsv.v;
    uint32_t now = timer_read32();
    for (uint8_t i = led_min; i < led_max; i++) {
        RGB_MATRIX_TEST_LED_FLAGS();
        rgb_t color = fire_color(i, now);
        rgb_matrix_region_set_color(params->region, i, scale8(color.r, brightness),
                                    scale8(color.g, brightness), scale8(color.b, brightness));
    }
    return rgb_matrix_check_finished_leds(led_max);
}
#endif
