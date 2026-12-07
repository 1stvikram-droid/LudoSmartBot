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
        if (image == null || image.isRecycled()) return null;
        final int scale = 3;
        final int w = image.getWidth() / scale, h = image.getHeight() / scale;
        if (w < 100 || h < 150) return null;

        // The original working bot identified the bottom-left seat from this
        // stable home-area sample. Keep that seat anchor instead of guessing
        // the player's colour from whichever colour happens to dominate below.
        float[] hsv = new float[3];
        int own = sampleGroup(image, .08f, .65f);
        if (own < 0) {
            int[] counts = new int[4];
            for (int y = (int)(h * .57f); y < (int)(h * .76f); y += 2) {
                for (int x = (int)(w * .03f); x < (int)(w * .38f); x += 2) {
                    int c = image.getPixel(Math.min(image.getWidth()-1, x*scale),
                                           Math.min(image.getHeight()-1, y*scale));
                    Color.colorToHSV(c, hsv);
                    int g = colorGroup(hsv);
                    if (g >= 0) counts[g]++;
                }
            }
            own = 0;
            for (int i=1;i<4;i++) if (counts[i] > counts[own]) own=i;
            if (counts[own] < 5) own = -1;
        }
        if (own < 0) return null;

        boolean[] seen = new boolean[w*h];
        int[] queue = new int[w*h];
        Token best = null;
        float bestScore = -Float.MAX_VALUE;

        // Search the actual track area, not the whole bottom half. Home bases
        // are excluded so a non-six roll cannot accidentally select a parked
        // token. Small, partial colour blobs are still retained as candidates.
        int y0 = (int)(h*.325f), y1=(int)(h*.75f);
        int x0=(int)(w*.03f), x1=(int)(w*.97f);
        for (int sy=y0; sy<y1; sy++) {
            for (int sx=x0; sx<x1; sx++) {
                if (isBottomHomeBase(sx, sy, w, h)) continue;
                int start=sy*w+sx;
                if (seen[start]) continue;
                int c=image.getPixel(sx*scale,sy*scale);
                Color.colorToHSV(c,hsv);
                if (colorGroup(hsv)!=own) { seen[start]=true; continue; }

                int head=0,tail=0,minX=sx,maxX=sx,minY=sy,maxY=sy,count=0;
                long sumX=0,sumY=0;
                queue[tail++]=start; seen[start]=true;
                while(head<tail) {
                    int p=queue[head++], x=p%w, y=p/w;
                    count++; sumX+=x; sumY+=y;
                    minX=Math.min(minX,x); maxX=Math.max(maxX,x);
                    minY=Math.min(minY,y); maxY=Math.max(maxY,y);
                    int[] ns={p-1,p+1,p-w,p+w};
                    for(int ni:ns) {
                        if(ni<0||ni>=w*h||seen[ni]) continue;
                        int nx=ni%w, ny=ni/w;
                        if(nx<x0||nx>=x1||ny<y0||ny>=y1||isBottomHomeBase(nx,ny,w,h)) {
                            seen[ni]=true; continue;
                        }
                        Color.colorToHSV(image.getPixel(nx*scale,ny*scale),hsv);
                        if(colorGroup(hsv)==own) {
                            seen[ni]=true;
                            if(tail<queue.length) queue[tail++]=ni;
                        }
                    }
                }
                int bw=maxX-minX+1,bh=maxY-minY+1;
                if(count<5||count>500||bw<3||bh<3||bw>34||bh>34) continue;
                float ratio=bw/(float)bh;
                if(ratio<.48f||ratio>1.9f) continue;
                float cx=sumX/(float)count, cy=sumY/(float)count;
                float dx=(cx-w*.5f)/(w*.5f), dy=(cy-h*.53f)/(h*.53f);
                float centrality=1f-(dx*dx+dy*dy)*.35f;
                float compact=count/(float)(bw*bh);
                float score=centrality + compact*.45f + Math.min(count,80)*.002f;
                if(score>bestScore) {
                    bestScore=score;
                    best=new Token(Math.round(cx*scale),Math.round(cy*scale),own,
                        Math.min(.90f,.48f+compact*.35f));
                }
            }
        }
        if (best != null) return best;

        // Six fallback: inspect each known bottom-left yard token position.
        // This is a deliberate low-confidence fallback, not a random board tap.
        if (dice == 6) {
            float[][] base={{.16f,.618f},{.278f,.618f},{.16f,.672f},{.278f,.672f}};
            Token yardBest=null;
            int yardScore=-1;
            for(float[] point:base) {
                int cx=(int)(image.getWidth()*point[0]);
                int cy=(int)(image.getHeight()*point[1]);
                int hits=0;
                for(int oy=-12;oy<=12;oy+=4) for(int ox=-12;ox<=12;ox+=4) {
                    int px=Math.max(0,Math.min(image.getWidth()-1,cx+ox));
                    int py=Math.max(0,Math.min(image.getHeight()-1,cy+oy));
                    Color.colorToHSV(image.getPixel(px,py),hsv);
                    if(colorGroup(hsv)==own) hits++;
                }
                if(hits>yardScore) {
                    yardScore=hits;
                    yardBest=new Token(cx,cy,own,Math.min(.68f,.35f+hits*.012f));
                }
            }
            if(yardBest!=null && yardScore>=3) return yardBest;
        }
        return null;
    }

    /** Returns true when the tapped token's colour is still present at its old location. */
    public static boolean hasTokenColorNear(Bitmap image, int x, int y, int expectedColor) {
        if (image == null || image.isRecycled() || expectedColor < 0) return false;
        float[] hsv = new float[3];
        int hits = 0;
        for (int oy=-18; oy<=18; oy+=6) {
            for (int ox=-18; ox<=18; ox+=6) {
                int px=Math.max(0,Math.min(image.getWidth()-1,x+ox));
                int py=Math.max(0,Math.min(image.getHeight()-1,y+oy));
                Color.colorToHSV(image.getPixel(px,py),hsv);
                if (colorGroup(hsv)==expectedColor) hits++;
            }
        }
        return hits >= 3;
    }

    private static int sampleGroup(Bitmap image, float nx, float ny) {
        int x=Math.max(0,Math.min(image.getWidth()-1,(int)(image.getWidth()*nx)));
        int y=Math.max(0,Math.min(image.getHeight()-1,(int)(image.getHeight()*ny)));
        float[] hsv=new float[3];
        Color.colorToHSV(image.getPixel(x,y),hsv);
        return colorGroup(hsv);
    }

    private static boolean isBottomHomeBase(int x,int y,int w,int h) {
        return x < w*.38f && y > h*.56f;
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
