package io.deepcontrol.mobile;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Art extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean sky;
    int program = 1;
    double progress = -1;
    Art(Context c, boolean sky) { super(c); this.sky = sky; setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    private void color(int c) { p.setStyle(Paint.Style.FILL); p.setColor(c); }
    private void line(Canvas c,float x,float y,float end,float y2,int col,float width) {
        color(col); p.setStrokeWidth(width); c.drawLine(x,y,end,y2,p);
    }
    private void star(Canvas c,float x,float y,float r) {
        Path s=new Path(); s.moveTo(x,y-r); s.quadTo(x+r*.16f,y-r*.16f,x+r,y);
        s.quadTo(x+r*.16f,y+r*.16f,x,y+r); s.quadTo(x-r*.16f,y+r*.16f,x-r,y);
        s.quadTo(x-r*.16f,y-r*.16f,x,y-r); color(0xffdbebaf); c.drawPath(s,p);
    }
    @Override protected void onDraw(Canvas c) {
        if (sky) { drawSky(c); return; }
        float d=getResources().getDisplayMetrics().density, w=getWidth()/d, h=getHeight()/d;
        c.save(); c.scale(d,d);
        int[][] points=Protocol.profile(program);
        if (points != null) {
            float left=31,right=w-10,top=9,bottom=h-20;
            p.setTypeface(Typeface.create("sans-serif",0)); p.setTextSize(10);
            for (int hz=0;hz<=40;hz+=20) {
                float y=bottom-(bottom-top)*hz/40;
                line(c,left,y,right,y,0xffdce2d8,1);
                color(0xff53665d); p.setTextAlign(Paint.Align.LEFT); c.drawText(""+hz,2,y+3,p);
            }
            Path path=new Path();
            for(int i=0;i<points.length;i++){
                float x=left+(right-left)*points[i][0]/1000f;
                float y=bottom-(bottom-top)*points[i][1]/40f;
                if(i==0) path.moveTo(x,y); else path.lineTo(x,y);
            }
            Path fill=new Path(path); fill.lineTo(right,bottom);fill.lineTo(left,bottom);fill.close();
            color(0x22478b64);c.drawPath(fill,p);color(0xff367355);
            p.setStrokeWidth(2.4f); p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);c.drawPath(path,p);
            if(progress>=0){
                float x=left+(right-left)*(float)progress;
                float y=bottom-(bottom-top)*(float)Protocol.frequency(points,progress)/40;
                line(c,x,top,x,bottom,0xffb69949,1);color(0xff927025);c.drawCircle(x,y,3.8f,p);
            }
            color(0xff53665d);
            p.setTextAlign(Paint.Align.LEFT);c.drawText("0 %",left,h-4,p);
            p.setTextAlign(Paint.Align.CENTER);c.drawText("50 %",(right+left)/2,h-4,p);
            p.setTextAlign(Paint.Align.RIGHT);c.drawText("100 %",right,h-4,p);
        }
        c.restore();
    }
    private void drawSky(Canvas c) {
        float w=getWidth(), h=getHeight(); c.save(); c.scale(w/340f,h/164f);
        c.drawColor(0xff153e35);
        p.setShader(new RadialGradient(284,63,131,0xff527655,0x00527655,Shader.TileMode.CLAMP));
        color(0xffffffff);c.drawRect(140,0,340,164,p);p.setShader(null);
        // Uneven orbital contours surround a single crescent.
        for(int i=0;i<9;i++){
            Path orbit=new Path(); float r=31+i*10;
            for(int a=0;a<=360;a+=3) {
                double angle=Math.toRadians(a);
                double rr=r*(1+.082*Math.cos(3*angle+.4)+.04*Math.sin(5*angle+.2));
                float x=290+(float)(rr*Math.cos(angle)*1.12);
                float y=64+(float)(rr*Math.sin(angle)*.85);
                if(a==0)orbit.moveTo(x,y);else orbit.lineTo(x,y);
            }
            orbit.close();color(0x667e9b73);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.7f);c.drawPath(orbit,p);
        }
        Path crescent=new Path();crescent.moveTo(290,44);crescent.cubicTo(269,47,265,76,286,84);
        crescent.cubicTo(298,89,310,82,314,72);crescent.cubicTo(290,80,276,60,290,44);crescent.close();
        color(0xffd9e9a1);c.drawPath(crescent,p);
        star(c,309,39,4);star(c,254,51,2);star(c,275,93,2.4f);
        color(0xffcbdba7);c.drawCircle(299,51,1.15f,p);c.drawCircle(261,74,.9f,p);
        c.restore();
    }
}
