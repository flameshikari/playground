#include "cube_ptp.h"
#include <cassert>
int main() {
    CubeTouch t;
    uint8_t input[19] = {3, 0x34, 0x61, 0x45, 7, 0x23, 0x51, 0x34};
    uint8_t dst[25];
    t.frame(input, 19, 123, 3, dst);
    assert(dst[23]==2 && dst[1]==3 && dst[2]==0x34 && dst[3]==1 && dst[4]==0x56 && dst[5]==4);
    input[0]=0;
    input[16]=2;
    t.frame(input,19,124,3,dst);
    assert(dst[23]==2 && dst[1]==1 && dst[2]==0x34 && dst[6]==7 && dst[24]==4);
    t.frame(input,19,125,3,dst);
    assert(dst[23]==1 && dst[1]==7);
    t.frame(nullptr,0,126,3,dst);
    assert(dst[23]==1 && dst[1]==5);
    t.frame(nullptr,0,127,3,dst);
    assert(dst[23]==0);
    for(int mask=0;mask<256;mask++) {
        unsigned n=0;
        memset(input,0,19);
        for(unsigned i=0;i<8 && n<4;i++) if(mask & (1<<i)) input[4*n++]=3|(i<<2);
        t.frame(input,19,mask,3,dst);
        assert(dst[23]<=4);
    }
}
