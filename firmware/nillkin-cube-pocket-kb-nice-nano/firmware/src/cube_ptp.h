#pragma once
#include <stdint.h>
#include <string.h>

// One Windows Precision Touchpad frame. Preserve physical units from Cube.
#define CUBE_FINGER \
    0x05,13, 0x09,34, 0xa1,2, 0xa4, \
    0x09,71, 0x09,66, 0x15,0, 0x25,1, 0x75,1, 0x95,2, 0x81,2, \
    0x09,81, 0x25,7, 0x75,3, 0x95,1, 0x81,2, 0x81,3, \
    0x05,1, 0x55,14, 0x65,17, 0x35,0, 0x75,16, \
    0x09,48, 0x26,0x5f,7, 0x46,0xb0,3, 0x81,2, \
    0x09,49, 0x26,0xdf,7, 0x46,0xf0,3, 0x81,2, 0xb4, 0xc0
static constexpr uint8_t ptp_descriptor[] = {
    5,13, 9,5, 0xa1,1, 0x85,1,
    CUBE_FINGER, CUBE_FINGER, CUBE_FINGER, CUBE_FINGER,
    // Scan time in 100 microsecond units, number of contacts, buttons.
    0x09,0x56, 0x55,0x0c, 0x66,1,0x10, 0x15,0, 0x27,255,255,0,0,
    0x35,0, 0x47,255,255,0,0, 0x75,16, 0x95,1, 0x81,2,
    0x55,0, 0x65,0, 0x45,0, 0x09,0x54, 0x25,4, 0x75,8, 0x81,2,
    5,9, 9,1, 9,2, 9,3, 0x25,1, 0x75,1, 0x95,3, 0x81,2, 0x95,5, 0x81,3,
    // Capabilities and unsigned 256-byte certification status.
    5,13, 0x85,2, 9,0x55, 9,0x59, 0x75,4, 0x95,2, 0x25,15, 0xb1,2,
    6,0,255, 0x85,3, 9,0xc5, 0x26,255,0, 0x75,8, 0x96,0,1, 0xb1,2, 0xc0,
    // Configuration collection
    5,13, 9,14, 0xa1,1, 0x85,4, 9,34, 0xa1,2,
    9,0x52, 0x15,0, 0x25,10, 0x75,8, 0x95,1, 0xb1,2, 0xc0,
    9,34, 0xa1,0, 0x85,5, 9,0x57, 9,0x58, 0x75,1, 0x95,2,
    0x25,1, 0xb1,2, 0x95,6, 0xb1,3, 0xc0, 0xc0
};
#undef CUBE_FINGER

struct CubeTouch {
    uint8_t last[8][5] = {};
    uint8_t active = 0;
    void frame(const uint8_t* src, unsigned len, uint16_t tick, uint8_t switches, uint8_t* dst) {
        memset(dst, 0, 25);
        dst[0] = 1;
        dst[21] = tick;
        dst[22] = tick >> 8;
        uint8_t next = 0;
        uint8_t current[8][5] = {};
        if (len >= 17) {
            if (switches & 2) dst[24] = (src[16] & 3) << 1;
            for (int i = 0; (switches & 1) && i < 4; ++i) {
                auto p = src + i*4;
                if (!(p[0] & 2)) continue;
                unsigned id = (p[0] >> 2) & 7;
                unsigned x = p[1] | ((p[2] & 15) << 8);
                unsigned y = (p[2] >> 4) | (p[3] << 4);
                if (x > 1887 || y > 2015) continue;
                next |= 1u << id;
                auto c = current[id];
                c[0] = p[0] & 31;
                c[1] = x; c[2] = x >> 8;
                c[3] = y; c[4] = y >> 8;
            }
        }
        // Keep the last coordinates for the mandatory lift frame.
        for (int id=0; id<8; ++id) {
            if (!(active & (1u << id))) continue;
            if (!(next & (1u << id))) last[id][0] &= ~2u;
            else memcpy(last[id], current[id], 5);
            memcpy(dst + 1 + 5*dst[23]++, last[id], 5);
        }
        for (int id=0; id<8; ++id) {
            if (!(next & (1u << id)) || (active & (1u << id))) continue;
            if (dst[23] == 4) { next &= ~(1u << id); continue; }
            memcpy(last[id], current[id], 5);
            memcpy(dst + 1 + 5*dst[23]++, current[id], 5);
        }
        active = next;
    }
};
