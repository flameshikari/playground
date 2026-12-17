// Host simulation of the keyboard's radio queue. No device or USB access.
#include <assert.h>
#include <stdbool.h>
#include <stdint.h>
#include <stdio.h>
#include <string.h>

#define LK_WIRELESS_ENABLE
#define NKRO_ENABLE
#define WIRELESS_NKRO_ENABLE

typedef struct { uint8_t mods, reserved, keys[6]; } report_keyboard_t;
typedef struct { uint8_t mods, bits[30]; } report_nkro_t;
typedef struct {
    void (*send_keyboard)(uint8_t *);
    void (*send_nkro)(uint8_t *);
    void (*send_consumer)(uint16_t);
} wt_func_t;
typedef enum { WT_CONNECTED, WT_PARING } wt_state_t;
enum { TRANSPORT_P2P4 = 4 };

static uint32_t now;
static int transport;
static uint32_t timer_read32(void) { return now; }
static uint32_t timer_elapsed32(uint32_t t) { return now - t; }
static wt_state_t wireless_get_state(void) { return WT_CONNECTED; }
static bool is_wireless_pin_code_entry(void) { return false; }
static int get_transport(void) { return transport; }
static void lpm_timer_reset(void) {}

#include "report_buffer.c"

static unsigned sent;
static uint8_t last_key, last_mods, last_type;
static void capture(uint8_t *report) {
    last_key = report[2];
    last_mods = report[0];
    last_type = REPORT_TYPE_KB;
    ++sent;
}
static void capture_nkro(uint8_t *report) {
    last_key = report[1];
    last_mods = report[0];
    last_type = REPORT_TYPE_NKRO;
    ++sent;
}
wt_func_t wireless_transport = {.send_keyboard = capture, .send_nkro = capture_nkro};

static void reset(void) {
    now = UINT32_MAX - 100; // Exercise timer wrap on a stalled release.
    transport = TRANSPORT_P2P4;
    report_buffer_init();
    report_buffer_set_inverval(1);
    link_stats = (link_stats_t){0};
    link_events = (link_events_t){0};
    sent = 0;
}

static void key(uint8_t code) {
    report_buffer_t report = {.type = REPORT_TYPE_KB, .keyboard.keys = {code}};
    assert(report_buffer_enqueue(&report));
}

static void tick(unsigned ms) {
    while (ms--) {
        ++now;
        report_buffer_task();
    }
}

static void release_after_stall(unsigned busy_ms) {
    reset();
    key(4);
    tick(2);
    assert(last_key == 4 && sent == 1);
    assert(!report_buffer_ack(REPORT_TYPE_CONSUMER, true));
    assert(report_buffer_get_retry());
    assert(report_buffer_ack(REPORT_TYPE_KB, true));
    key(0);
    tick(2);
    uint8_t host_key = 4;
    for (unsigned ms = 0, handled = 1; ms < 3000; ++ms, tick(1)) {
        if (handled == sent) continue;
        ++handled;
        bool accepted = ms >= busy_ms;
        assert(report_buffer_ack(REPORT_TYPE_KB, accepted));
        report_buffer_set_inverval(accepted ? 1 : 11);
        if (accepted) host_key = last_key;
    }
    assert(!host_key && !report_buffer_get_retry() && report_buffer_is_empty());
    if (!busy_ms) assert(sent == 2);
    if (busy_ms > 360) assert(link_stats.exhausted == 1 && link_stats.resyncs);
}

static void replace_or_cancel(bool disconnect) {
    reset();
    key(0);
    tick(100);
    assert(link_stats.exhausted == 1 && report_buffer_get_retry());
    if (disconnect) {
        report_buffer_init();
    } else {
        key(5);
        tick(2);
        assert(last_key == 5 && report_buffer_ack(REPORT_TYPE_KB, true));
    }
    tick(6000);
    assert(!link_stats.resyncs && !report_buffer_get_retry());
}

static void last_attempt(bool acknowledged) {
    reset();
    key(0);
    tick(92);
    assert(sent == 31 && report_buffer_get_retry());
    if (acknowledged) assert(report_buffer_ack(REPORT_TYPE_KB, true));
    tick(6000);
    assert(!report_buffer_get_retry());
    assert(link_stats.exhausted == (acknowledged ? 0 : 1));
    assert(link_stats.resyncs == (acknowledged ? 0 : 20));
}

static void queue_state(uint8_t type, uint8_t code, uint8_t mods) {
    report_buffer_t report = {.type = type};
    if (type == REPORT_TYPE_NKRO) {
        report.nkro.bits[0] = code;
        report.nkro.mods = mods;
    } else {
        report.keyboard.keys[0] = code;
        report.keyboard.mods = mods;
    }
    assert(report_buffer_enqueue(&report));
}

static void retried_press(uint8_t type) {
    queue_state(type, 4, 0);
    tick(2);
    queue_state(type, 0, 0);
    tick(3);
    assert(sent == 2 && last_key == 4 && last_type == type);
    tick(1);
    assert(report_buffer_ack(type, true)); // First press ACK.
    tick(1);
    assert(sent == 3 && !last_key && !last_mods && last_type == type);
    tick(1);
    assert(report_buffer_ack(type, true)); // Late ACK of the press retry.
}

static void delayed_ack(uint8_t type) {
    reset();
    retried_press(type);
    // The first release was rejected after the queue had accepted a stale ACK.
    assert(!report_buffer_ack(type, false));
    tick(49);
    assert(sent == 3);
    tick(1);
    assert(sent == 4 && last_type == type && !last_key && !last_mods);
    tick(1000);
    assert(sent == 4 && !report_buffer_get_retry() && !link_stats.resyncs);
    assert(link_events.guarded_releases == 1 && link_events.reports == 2);

    reset();
    retried_press(type);
    tick(49);
    queue_state(type, 5, 2);
    tick(1);
    assert(report_buffer_ack(type, true));
    tick(60);
    assert(sent == 4 && last_key == 5 && last_mods == 2);
    queue_state(type, 0, 2); // Remaining modifier must stay down.
    tick(1);
    assert(report_buffer_ack(type, true));
    tick(60);
    assert(sent == 5 && !last_key && last_mods == 2);
    queue_state(type, 0, 0);
    tick(1);
    assert(report_buffer_ack(type, true));
    tick(50);
    assert(sent == 7 && !last_key && !last_mods && link_events.guarded_releases == 1);

    reset();
    retried_press(type);
    report_buffer_init();
    tick(500);
    assert(sent == 3 && !link_events.guarded_releases);

    reset();
    transport = 2; // Bluetooth.
    retried_press(type);
    tick(500);
    assert(sent == 3 && !link_events.guarded_releases);
}

static void event_times(void) {
    reset();
    link_events_t events = report_buffer_events();
    assert(sizeof(events) == 28 && events.disconnect_ms == UINT32_MAX && events.retry_ms == UINT32_MAX);
    assert(events.stall_ms == UINT32_MAX && events.slow_scan_ms == UINT32_MAX);
    key(4);
    tick(2);
    key(0);
    tick(51);
    assert(report_buffer_ack(REPORT_TYPE_KB, true));
    tick(2);
    assert(report_buffer_ack(REPORT_TYPE_KB, true));
    tick(100);
    events = report_buffer_events();
    assert(events.uptime_ms == now && events.max_queue_ms == 53);
    assert(events.stall_ms == 100 && events.retry_ms == 102 && events.reports == 2);
    assert(report_buffer_events().stall_ms == 100);
    report_buffer_init();
    tick(10);
    assert(report_buffer_events().stall_ms == 110);
}

static void overflow(unsigned offset) {
    reset();
    report_buffer_t r;
    for (unsigned i = 0; i < offset; ++i) {
        key(4);
        assert(report_buffer_dequeue(&r));
    }
    for (unsigned i = 0; i < 255; ++i) {
        r = (report_buffer_t){.type = 1 + i % 3};
        if (r.type == REPORT_TYPE_NKRO) r.nkro.bits[0] = i;
        if (r.type == REPORT_TYPE_CONSUMER) r.consumer = i;
        assert(report_buffer_enqueue(&r));
    }
    key(0);
    assert(link_stats.overflows == 1 && link_stats.peak_depth == 255);
    assert(report_buffer_dequeue(&r) && r.type == REPORT_TYPE_NKRO && r.nkro.bits[0] == 253);
    assert(report_buffer_dequeue(&r) && r.type == REPORT_TYPE_CONSUMER && r.consumer == 254);
    assert(report_buffer_dequeue(&r) && r.type == REPORT_TYPE_KB && !r.keyboard.keys[0]);
    assert(report_buffer_is_empty());
}

int main(void) {
    const unsigned stalls[] = {0, 200, 350, 361, 400, 800, 1200, 2000, 2750};
    for (unsigned i = 0; i < sizeof(stalls) / sizeof(*stalls); ++i) release_after_stall(stalls[i]);
    replace_or_cancel(false);
    replace_or_cancel(true);
    last_attempt(false);
    last_attempt(true);
    delayed_ack(REPORT_TYPE_KB);
    delayed_ack(REPORT_TYPE_NKRO);
    event_times();
    for (unsigned i = 0; i < 256; ++i) overflow(i);
    puts("Radio queue tests passed");
}
