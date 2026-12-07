package com.custom.ludobot;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;

/**
 * Offline, screenshot-only visual primitives for standard Ludo boards.
 * This class deliberately returns "unknown" rather than guessing when the
 * screenshot does not contain a clean die face or a consistent token blob.
 */
public final class LudoVision {
    private LudoVision() {}

    public static final class Die {
        public final int x, y, value;
        public final float confidence;
        Die(int x, int y, int value, float confidence) {
            this.x=x; this.y=y; this.value=value; this.confidence=confidence;
        }
    }

    public static final class Token {
        public final int x, y, color;
        public final float confidence;
        Token(int x, int y, int color, float confidence) {
            this.x=x; this.y=y; this.color=color; this.confidence=confidence;
        }
    }

    /** Detect a white die face and count its pip clusters, not merely white pixels. */
    public static Die readDie(Bitmap image) {
        if (image == null || image.isRecycled()) return null;
        final int scale = Math.max(2, Math.min(4, Math.max(image.getWidth(), image.getHeight()) / 360));
        final int w=image.getWidth()/scale, h=image.getHeight()/scale;
        final int min=Math.max(9, Math.min(w,h)/42), max=Math.max(min+2, Math.min(w,h)/17);
        Die best=null;
        for (int size=min; size<=max; size+=2) {
            int stride=Math.max(2,size/5);
            for (int cy=(int)(h*.42); cy<(int)(h*.94); cy+=stride) {
                for (int cx=(int)(w*.06); cx<(int)(w*.94); cx+=stride) {
                    int left=cx-size/2, top=cy-size/2;
                    if(left<0||top<0||left+size>=w||top+size>=h) continue;
                    int bright=0, dark=0, total=0;
                    int inner=Math.max(1,size/6);
                    boolean[] dots=new boolean[size*size];
                    for(int yy=inner;yy<size-inner;yy++) for(int xx=inner;xx<size-inner;xx++) {
                        int c=image.getPixel((left+xx)*scale,(top+yy)*scale);
                        int r=Color.red(c),g=Color.green(c),b=Color.blue(c);
                        if(r>218&&g>218&&b>218) bright++;
                        if(r<95&&g<95&&b<95) { dark++; dots[yy*size+xx]=true; }
                        total++;
                    }
                    if(total==0) continue;
                    float br=bright/(float)total, dr=dark/(float)total;
                    if(br<.56f||dr<.008f||dr>.19f) continue;
                    int components=countComponents(dots,size);
                    if(components<1||components>6) continue;
                    float shape=1f-Math.min(1f,Math.abs(br-.88f));
                    float pip=1f-Math.min(1f,Math.abs(dr-.045f)*8f);
                    float confidence=.42f*br+.28f*shape+.30f*pip;
                    if(best==null||confidence>best.confidence)
                        best=new Die(cx*scale,cy*scale,components,confidence);
                }
            }
        }
        return best!=null&&best.confidence>=.72f?best:null;
    }

    private static int countComponents(boolean[] mask,int n) {
        boolean[] seen=new boolean[mask.length];
        int[] q=new int[mask.length];
        int count=0;
        for(int i=0;i<mask.length;i++) {
            if(!mask[i]||seen[i]) continue;
            int head=0,tail=0;
            q[tail++]=i; seen[i]=true;
            int pixels=0;
            while(head<tail) {
                int p=q[head++]; pixels++;
                int x=p%n,y=p/n;
                for(int dy=-1;dy<=1;dy++) for(int dx=-1;dx<=1;dx++) {
                    if(dx==0&&dy==0) continue;
                    int nx=x+dx,ny=y+dy;
                    if(nx<0||ny<0||nx>=n||ny>=n) continue;
                    int ni=ny*n+nx;
                    if(mask[ni]&&!seen[ni]) { seen[ni]=true; q[tail++]=ni; }
                }
            }
            if(pixels>=2) count++;
        }
        return count;
    }

    /**
     * Finds saturated circular token-like blobs in the bottom half. The most
     * frequent bottom-seat hue is treated as the player's colour; opponent
     * colours are excluded. Yard tokens are preferred on a six, otherwise
     * tokens nearest the track centre are preferred.
     */
    public static Token findBottomToken(Bitmap image, int dice) {
        if(image==null||image.isRecycled()) return null;
        final int scale=3, w=image.getWidth()/scale, h=image.getHeight()/scale;
        final int yStart=(int)(h*.48f);
        int[] hueCount=new int[4];
        float[] hsv=new float[3];
        for(int y=(int)(h*.60f);y<h;y+=2) for(int x=0;x<w;x+=2) {
            int c=image.getPixel(Math.min(image.getWidth()-1,x*scale),Math.min(image.getHeight()-1,y*scale));
            Color.colorToHSV(c,hsv);
            int g=colorGroup(hsv);
            if(g>=0) hueCount[g]++;
        }
        int own=0;
        for(int i=1;i<4;i++) if(hueCount[i]>hueCount[own]) own=i;
        if(hueCount[own]<8) return null;

        boolean[] seen=new boolean[w*h];
        int[] q=new int[w*h];
        Token best=null; float bestScore=-Float.MAX_VALUE;
        for(int sy=yStart;sy<h-2;sy++) for(int sx=2;sx<w-2;sx++) {
            int start=sy*w+sx;
            if(seen[start]) continue;
            int c=image.getPixel(sx*scale,sy*scale);
            Color.colorToHSV(c,hsv);
            int group=colorGroup(hsv);
            if(group!=own) { seen[start]=true; continue; }
            int head=0,tail=0,minX=sx,maxX=sx,minY=sy,maxY=sy,count=0;
            long sumX=0,sumY=0;
            q[tail++]=start; seen[start]=true;
            while(head<tail) {
                int p=q[head++],x=p%w,y=p/w;
                count++; sumX+=x; sumY+=y;
                minX=Math.min(minX,x); maxX=Math.max(maxX,x);
                minY=Math.min(minY,y); maxY=Math.max(maxY,y);
                int[] ns={p-1,p+1,p-w,p+w};
                for(int ni:ns) {
                    if(ni<0||ni>=w*h||seen[ni]) continue;
                    int nx=ni%w,ny=ni/w;
                    if(nx<2||nx>=w-2||ny<yStart||ny>=h) { seen[ni]=true; continue; }
                    int nc=image.getPixel(nx*scale,ny*scale);
                    Color.colorToHSV(nc,hsv);
                    if(colorGroup(hsv)==own) { seen[ni]=true; if(tail<q.length) q[tail++]=ni; }
                }
            }
            int bw=maxX-minX+1,bh=maxY-minY+1;
            if(count<10||count>300||bw<4||bh<4||bw>28||bh>28) continue;
            float ratio=bw/(float)bh;
            if(ratio<.62f||ratio>1.55f) continue;
            float x=sumX/(float)count,y=sumY/(float)count;
            boolean yard=y>h*.68f&&(x<w*.42f||x>w*.58f);
            if(dice!=6&&yard) continue;
            float cx=w*.5f,cy=h*.58f;
            float distance=(float)(Math.pow((x-cx)/(w*.5f),2)+Math.pow((y-cy)/(h*.5f),2));
            float score=(yard&&dice==6?2.0f:0f)-distance;
            if(score>bestScore) {
                bestScore=score;
                best=new Token((int)(x*scale),(int)(y*scale),own,Math.min(.95f,.55f+count/500f));
            }
        }
        return best!=null&&best.confidence>=.56f?best:null;
    }

    private static int colorGroup(float[] hsv) {
        if(hsv[1]<.52f||hsv[2]<.28f) return -1;
        float h=hsv[0];
        if(h<18||h>=345) return 0;
        if(h>=35&&h<78) return 1;
        if(h>=78&&h<165) return 2;
        if(h>=185&&h<260) return 3;
        return -1;
    }
}
