#include "link_policy.h"
#include <cassert>

int main() {
    assert(auto_power(127, 127) == 0);
    assert(auto_power(127, 4) == 4);
    assert(auto_power(-55, 0) == 0);
    assert(auto_power(-67, 0) == 4);
    assert(auto_power(-64, 4) == 4);
    assert(auto_power(-60, 4) == 0);
    assert(auto_power(-80, 4) == 8);
    assert(auto_power(-77, 8) == 8);
    assert(auto_power(-73, 8) == 4);
    assert(auto_power(-55, 8) == 0);
}
