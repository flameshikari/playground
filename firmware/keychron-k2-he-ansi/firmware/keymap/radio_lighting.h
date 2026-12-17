// SPDX-License-Identifier: GPL-2.0-or-later
#pragma once

enum layers {
    MAC_BASE,
    MAC_FN,
    WIN_BASE,
    WIN_FN,
};

void init_led_distances(void);
void release_wave_task(void);
