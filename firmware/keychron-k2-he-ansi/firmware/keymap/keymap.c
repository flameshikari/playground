/* Copyright 2024 ~ 2025 @ Keychron (https://www.keychron.com)
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 2 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

#include QMK_KEYBOARD_H
#include "keychron_common.h"
#include "battery.h"
#include "backlit_indicator.h"
#include "keychron_raw_hid.h"
#include "lpm.h"
#include "raw_hid.h"
#include "report_buffer.h"
#include "transport.h"
#include "usb_descriptor.h"
#include "wireless.h"

#include "radio_lighting.h"

#define FN_MAC MO(MAC_FN)
#define FN_WIN MO(WIN_FN)

// clang-format off
const uint16_t PROGMEM keymaps[][MATRIX_ROWS][MATRIX_COLS] = {
    [MAC_BASE] = LAYOUT_ansi_84(
        KC_ESC,   KC_BRID,  KC_BRIU,  KC_MCTRL, KC_LNPAD, UG_VALD,  UG_VALU,  KC_MPRV,  KC_MPLY,  KC_MNXT,  KC_MUTE,  KC_VOLD,  KC_VOLU,  KC_SNAP,  KC_DEL,   UG_NEXT,
        KC_GRV,   KC_1,     KC_2,     KC_3,     KC_4,     KC_5,     KC_6,     KC_7,     KC_8,     KC_9,     KC_0,     KC_MINS,  KC_EQL,   KC_BSPC,            KC_PGUP,
        KC_TAB,   KC_Q,     KC_W,     KC_E,     KC_R,     KC_T,     KC_Y,     KC_U,     KC_I,     KC_O,     KC_P,     KC_LBRC,  KC_RBRC,  KC_BSLS,            KC_PGDN,
        KC_CAPS,  KC_A,     KC_S,     KC_D,     KC_F,     KC_G,     KC_H,     KC_J,     KC_K,     KC_L,     KC_SCLN,  KC_QUOT,            KC_ENT,             KC_HOME,
        KC_LSFT,            KC_Z,     KC_X,     KC_C,     KC_V,     KC_B,     KC_N,     KC_M,     KC_COMM,  KC_DOT,   KC_SLSH,            KC_RSFT,  KC_UP,    KC_END,
        KC_LCTL,  KC_LOPTN, KC_LCMMD,                               KC_SPC,                                 KC_RCMMD, FN_MAC,   KC_RCTL,  KC_LEFT,  KC_DOWN,  KC_RGHT),

    [MAC_FN] = LAYOUT_ansi_84(
        _______,  KC_F1,    KC_F2,    KC_F3,    KC_F4,    KC_F5,    KC_F6,    KC_F7,    KC_F8,    KC_F9,    KC_F10,   KC_F11,   KC_F12,   _______,  _______,  UG_TOGG,
        _______,  BT_HST1,  BT_HST2,  BT_HST3,  P2P4G,    _______,  _______,  _______,  _______,  _______,  _______,  _______,  _______,  _______,            _______,
        UG_TOGG,  UG_NEXT,  UG_VALU,  UG_HUEU,  UG_SATU,  UG_SPDU,  _______,  _______,  _______,  _______,  _______,  _______,  _______,  _______,            _______,
        _______,  UG_PREV,  UG_VALD,  UG_HUED,  UG_SATD,  UG_SPDD,  _______,  _______,  _______,  _______,  _______,  _______,            _______,            _______,
        _______,            _______,  _______,  _______,  _______,  BAT_LVL,  _______,  _______,  _______,  _______,  _______,            _______,  _______,  _______,
        _______,  _______,  _______,                                _______,                                _______,  _______,  _______,  _______,  _______,  _______),

    [WIN_BASE] = LAYOUT_ansi_84(
        KC_ESC,   KC_F1,    KC_F2,    KC_F3,    KC_F4,    KC_F5,    KC_F6,    KC_F7,    KC_F8,    KC_F9,    KC_F10,   KC_F11,   KC_F12,   KC_PSCR,  KC_DEL,   UG_NEXT,
        KC_GRV,   KC_1,     KC_2,     KC_3,     KC_4,     KC_5,     KC_6,     KC_7,     KC_8,     KC_9,     KC_0,     KC_MINS,  KC_EQL,   KC_BSPC,            KC_PGUP,
        KC_TAB,   KC_Q,     KC_W,     KC_E,     KC_R,     KC_T,     KC_Y,     KC_U,     KC_I,     KC_O,     KC_P,     KC_LBRC,  KC_RBRC,  KC_BSLS,            KC_PGDN,
        KC_CAPS,  KC_A,     KC_S,     KC_D,     KC_F,     KC_G,     KC_H,     KC_J,     KC_K,     KC_L,     KC_SCLN,  KC_QUOT,            KC_ENT,             KC_HOME,
        KC_LSFT,            KC_Z,     KC_X,     KC_C,     KC_V,     KC_B,     KC_N,     KC_M,     KC_COMM,  KC_DOT,   KC_SLSH,            KC_RSFT,  KC_UP,    KC_END,
        KC_LCTL,  KC_LGUI,  KC_LALT,                                KC_SPC,                                 KC_RALT,  FN_WIN,   KC_RCTL,  KC_LEFT,  KC_DOWN,  KC_RGHT),

    [WIN_FN] = LAYOUT_ansi_84(
        _______,  KC_BRID,  KC_BRIU,  KC_TASK,  KC_FILE,  UG_VALD,  UG_VALU,  KC_MPRV,  KC_MPLY,  KC_MNXT,  KC_MUTE,  KC_VOLD,  KC_VOLU,  _______,  _______,  UG_TOGG,
        _______,  BT_HST1,  BT_HST2,  BT_HST3,  P2P4G,    _______,  _______,  _______,  _______,  _______,  _______,  _______,  _______,  _______,            _______,
        UG_TOGG,  UG_NEXT,  UG_VALU,  UG_HUEU,  UG_SATU,  UG_SPDU,  _______,  _______,  _______,  _______,  _______,  _______,  _______,  _______,            _______,
        _______,  UG_PREV,  UG_VALD,  UG_HUED,  UG_SATD,  UG_SPDD,  _______,  _______,  _______,  _______,  _______,  _______,            _______,            _______,
        _______,            _______,  _______,  _______,  _______,  BAT_LVL,  _______,  _______,  _______,  _______,  _______,            _______,  _______,  _______,
        _______,  _______,  _______,                                _______,                                _______,  _______,  _______,  _______,  _______,  _______)
};

// clang-format on
enum { LIGHT_ROW = 0, LIGHT_COL = 15, LOCK_HOLD_MS = 3000 };
#define LIGHT_LOCK_MASK   0x00FFFFFFu
#define LIGHT_LOCK_STORED 0x004F434Bu
#define FN_LAYERS ((1u << MAC_FN) | (1u << WIN_FN))

static bool lighting_locked;
static bool light_hold_pending;
static uint32_t light_pressed_at;

void keyboard_post_init_user(void) {
    init_led_distances();
    // Older builds stored Digital Rain + wave after the removed custom modes.
    if (rgb_matrix_get_mode() >= RGB_MATRIX_EFFECT_MAX) {
        rgb_matrix_mode(RGB_MATRIX_CUSTOM_DIGITAL_RAIN_RELEASE);
    }
    lighting_locked = (eeconfig_read_user() & LIGHT_LOCK_MASK) == LIGHT_LOCK_STORED;
}

// Called on each scan and when either half of the chord is released.
static void update_light_hold(bool released) {
    if (!light_hold_pending) return;
    if (timer_elapsed32(light_pressed_at) >= LOCK_HOLD_MS) {
        light_hold_pending = false;
        lighting_locked = !lighting_locked;
        eeconfig_update_user((eeconfig_read_user() & ~LIGHT_LOCK_MASK) | (lighting_locked ? LIGHT_LOCK_STORED : 0));
        RGB color = lighting_locked ? (RGB){.r = 64} : (RGB){.g = 64};
        backlight_indicator_start(150, 100, 1, color);
    } else if (released) {
        light_hold_pending = false;
        if (!lighting_locked) rgb_matrix_toggle();
    }
}

layer_state_t layer_state_set_user(layer_state_t state) {
    if (!(state & FN_LAYERS)) update_light_hold(true);
    return state;
}

// Decimal Windows Alt codes for the free ANSI keys in Birman's Windows 3.7 layout.
// Values below 32 are legacy keypad glyphs (no leading zero); the rest use CP1251.
static const struct {
    uint8_t key, plain, shifted;
} typography[] = {
    {KC_5, 137, 0},       // ‰
    {KC_6, 24, 0},        // ↑
    {KC_9, 27, 139},      // ← ‹
    {KC_0, 26, 155},      // → ›
    {KC_MINS, 150, 151},  // – — (existing binding)
    {KC_EQL, 0, 177},     // ±
    {KC_I, 179, 178},     // і І
    {KC_LBRC, 91, 123},   // [ {
    {KC_RBRC, 93, 125},   // ] }
    {KC_K, 147, 145},     // “ ‘
    {KC_L, 148, 146},     // ” ’
    {KC_SCLN, 145, 0},    // ‘
    {KC_QUOT, 146, 0},    // ’
    {KC_X, 0, 183},       // ·
    {KC_C, 169, 0},       // ©
    {KC_V, 25, 0},        // ↓
    {KC_M, 0, 149},       // •
    {KC_COMM, 171, 132},  // « „
    {KC_DOT, 187, 147},   // » “
    {KC_SLSH, 133, 0},    // …
    {KC_SPC, 160, 0},     // no-break space
};

static void tap_keypad_digit(uint8_t digit) {
    tap_code(digit == 0 ? KC_P0 : KC_P1 + digit - 1);
}

static void type_alt_code(uint8_t value) {
    const uint8_t mods = get_mods();
    const uint8_t weak = get_weak_mods();
    const bool enable_num_lock = !host_keyboard_led_state().num_lock;
    clear_mods();
    clear_weak_mods();
    clear_oneshot_mods();
    send_keyboard_report();
    if (enable_num_lock) tap_code(KC_NUM);
    register_code(KC_LALT);
    if (value >= 32) {
        tap_keypad_digit(0);
        tap_keypad_digit(value / 100);
    }
    tap_keypad_digit(value / 10 % 10);
    tap_keypad_digit(value % 10);
    unregister_code(KC_LALT);
    if (enable_num_lock) tap_code(KC_NUM);
    set_mods(mods);
    set_weak_mods(weak);
    send_keyboard_report();
}

static bool process_typography(uint16_t keycode, keyrecord_t *record) {
    static matrix_row_t consumed[MATRIX_ROWS];
    keypos_t pos = record->event.key;
    if (pos.row >= MATRIX_ROWS || pos.col >= MATRIX_COLS) return true;
    matrix_row_t bit = (matrix_row_t)1 << pos.col;
    if (!record->event.pressed) {
        if (!(consumed[pos.row] & bit)) return true;
        consumed[pos.row] &= ~bit;
        return false;
    }
    if (get_highest_layer(layer_state) != WIN_FN || keymap_key_to_keycode(WIN_FN, pos) != KC_TRNS) return true;
    // Fn+P+Z/X/C selects an HE profile directly from the matrix.
    if (matrix_is_on(2, 10)) return true;
    uint8_t mods = get_mods() | get_weak_mods() | get_oneshot_mods();
    if (mods & ~MOD_MASK_SHIFT) return true;
    for (unsigned i = 0; i < ARRAY_SIZE(typography); i++) {
        if (typography[i].key != keycode) continue;
        uint8_t value = mods & MOD_MASK_SHIFT ? typography[i].shifted : typography[i].plain;
        if (!value) return true;
        consumed[pos.row] |= bit;
        type_alt_code(value);
        return false;
    }
    return true;
}

bool process_record_user(uint16_t keycode, keyrecord_t *record) {
    if (!process_typography(keycode, record)) return false;
    if (record->event.key.row == LIGHT_ROW && record->event.key.col == LIGHT_COL) {
        if (record->event.pressed && keycode == UG_TOGG && (layer_state & FN_LAYERS)) {
            light_pressed_at = timer_read32();
            light_hold_pending = true;
            return false;
        }
        if (!record->event.pressed && light_hold_pending) {
            update_light_hold(true);
            return false;
        }
    }
    return !(lighting_locked && (IS_UNDERGLOW_KEYCODE(keycode) || IS_RGB_MATRIX_KEYCODE(keycode) || IS_RGB_KEYCODE(keycode)));
}

enum { BATTERY_REPORT = 0xA4, MODEL_K2_HE = 2, REPORT_INTERVAL_MS = 2000, REPORT_IDLE_MS = 350, EFFECT_DESCRIPTOR = 0xE0 };
static uint32_t last_report;
static uint32_t last_link_command;
static uint32_t previous_scan;
static transport_t scan_transport;

void matrix_scan_user(void) {
    uint32_t now = timer_read32();
    transport_t transport = get_transport();
    if (transport != TRANSPORT_NONE && transport == scan_transport) {
        uint32_t gap = now - previous_scan;
        if (gap >= 10) {
            ++link_stats.slow_scans;
            link_events.slow_scan_ms = now;
        }
        if (gap > link_stats.max_scan_ms) link_stats.max_scan_ms = gap > UINT16_MAX ? UINT16_MAX : gap;
    }
    previous_scan = now;
    scan_transport = transport;
}

void lpm_enter_low_power_kb(void) {
    scan_transport = TRANSPORT_NONE;
}

void suspend_power_down_user(void) {
    scan_transport = TRANSPORT_NONE;
}

static void send_battery_report(uint8_t src) {
    uint16_t mv = battery_get_voltage();
    uint8_t state = BAT_NOT_CHARGING;
    if (usb_power_connected()) {
        state = gpio_read_pin(BAT_CHARGING_PIN) == BAT_CHARGING_LEVEL ? BAT_CHARGING : BAT_FULL_CHARGED;
    }
    uint8_t report[RAW_EPSIZE] = {
        BATTERY_REPORT, battery_get_percentage(), mv & 0xff, mv >> 8, state, get_transport(),
        MODEL_K2_HE
    };
    kc_raw_hid_send(src, report, sizeof(report));
}

// A8 E0 index -> A8 E0 'K' 1 index count mode flags name[24].
bool keymap_raw_hid_rx(uint8_t src, uint8_t *data, uint8_t length) {
    if (length != RAW_EPSIZE) return false;
    if (data[0] == 0xAC && src == RAW_HID_SRC_USB && memcmp(data + 1, "BOOT", 4) == 0) {
        kc_raw_hid_send(src, data, length);
        wait_ms(20);
        reset_keyboard();
        return true;
    }
    if (src == RAW_HID_SRC_WIRELESS) last_link_command = timer_read32();

    // AD 'K' '2' 00/02 -> 01 counters or 03 event ages, little-endian on STM32.
    if (data[0] == 0xAD && data[1] == 'K' && data[2] == '2') {
        _Static_assert(sizeof(link_stats_t) == RAW_EPSIZE - 4, "Unexpected diagnostics size");
        _Static_assert(sizeof(link_events_t) == RAW_EPSIZE - 4, "Unexpected event diagnostics size");
        if (data[3] == 0) {
            data[3] = 1;
            memcpy(data + 4, &link_stats, sizeof(link_stats));
        } else if (data[3] == 2) {
            link_events_t events = report_buffer_events();
            data[3] = 3;
            memcpy(data + 4, &events, sizeof(events));
        } else {
            return false;
        }
        kc_raw_hid_send(src, data, length);
        return true;
    }

    if (data[0] == BATTERY_REPORT) {
        if (!battery_power_on_sample()) {
            send_battery_report(src);
            if (src == RAW_HID_SRC_WIRELESS) last_report = timer_read32();
        }
        return true;
    }
    if (data[0] != KC_KEYCHRON_RGB || data[1] != EFFECT_DESCRIPTOR) return false;

    enum { EFFECT_SPEED = 1, EFFECT_BRIGHTNESS = 2 };
    static const struct {
        uint8_t mode, flags;
        char name[24];
    } effects[] = {
        {RGB_MATRIX_CUSTOM_DIGITAL_RAIN_RELEASE, EFFECT_SPEED | EFFECT_BRIGHTNESS, "Digital Rain + Wave"},
        {RGB_MATRIX_CUSTOM_FIRE_BURST, EFFECT_SPEED | EFFECT_BRIGHTNESS, "Fire Burst"},
    };
    uint8_t index = data[2];
    memset(data + 2, 0, length - 2);
    data[2] = 'K';
    data[3] = 1;
    data[4] = index;
    data[5] = ARRAY_SIZE(effects);
    if (index < ARRAY_SIZE(effects)) {
        data[6] = effects[index].mode;
        data[7] = effects[index].flags;
        memcpy(data + 8, effects[index].name, sizeof(effects[index].name));
    }
    kc_raw_hid_send(src, data, length);
    return true;
}

void housekeeping_task_user(void) {
    update_light_hold(false);
    release_wave_task();

    uint32_t elapsed = timer_elapsed32(last_report);
    if (elapsed < REPORT_INTERVAL_MS) return;
    if (get_transport() != TRANSPORT_P2P4 || wireless_get_state() != WT_CONNECTED || battery_power_on_sample()) return;
    if (!report_buffer_is_empty() || report_buffer_get_retry()) return;
    // The queue can be empty between keystrokes or while a key is held.
    if (last_matrix_activity_elapsed() < REPORT_IDLE_MS) return;
    for (uint8_t row = 0; row < MATRIX_ROWS; ++row) {
        if (matrix_get_row(row)) return;
    }
    // Leave room for a command reply, but keep listeners updated during continuous RGB traffic.
    if (timer_elapsed32(last_link_command) < 80 && elapsed < 5000) return;
    last_report = timer_read32();
    send_battery_report(RAW_HID_SRC_WIRELESS);
}
