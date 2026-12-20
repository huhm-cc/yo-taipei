# 遊台北 15 秒像素風介紹影片：在 270x480 的像素畫布上畫，最近鄰放大 4 倍到 1080x1920
import json, math, subprocess, sys
from PIL import Image, ImageDraw, ImageFont

W, H, S, FPS = 270, 480, 4, 30
F11 = ImageFont.truetype('composeApp/src/commonMain/composeResources/font/cubic_11.ttf', 11)
F22 = ImageFont.truetype('composeApp/src/commonMain/composeResources/font/cubic_11.ttf', 22)
F33 = ImageFont.truetype('composeApp/src/commonMain/composeResources/font/cubic_11.ttf', 33)
CREAM=(247,243,232); PAPER=(255,252,243); INK=(34,32,30); BRICK=(200,90,50); YEL=(232,168,23)
SKY1=(143,198,232); SKY2=(185,221,240); SAND=(244,227,181); MUTED=(140,130,115); GREEN=(62,142,90); BLUE=(46,117,182)
LOGO=open('promo/logo-pattern.txt').read().split('\n')
LCOL={'r':BRICK,'k':INK,'c':PAPER,'y':YEL}

def text(d, xy, s, f=F11, fill=INK, anchor='la'):
    d.text(xy, s, font=f, fill=fill, anchor=anchor)

def logo(d, x, y, k):
    for j,row in enumerate(LOGO):
        for i,ch in enumerate(row):
            if ch in LCOL: d.rectangle([x+i*k, y+j*k, x+i*k+k-1, y+j*k+k-1], fill=LCOL[ch])

def box(d, x0,y0,x1,y1, fill=PAPER, sh=3):
    d.rectangle([x0+sh,y0+sh,x1+sh,y1+sh], fill=INK)
    d.rectangle([x0,y0,x1,y1], fill=fill, outline=INK, width=2)

def sky(d, t, h=140):
    d.rectangle([0,0,W,h//2], fill=SKY1); d.rectangle([0,h//2,W,h], fill=SKY2)
    for k,(cy,sp) in enumerate([(22,6),(46,4),(70,8)]):
        cx = int((k*97 + t*sp) % (W+40)) - 20
        d.rectangle([cx,cy,cx+18,cy+4], fill=PAPER); d.rectangle([cx+4,cy-3,cx+13,cy], fill=PAPER)

def skyline(d, ybase, t):
    seed=7; x=0
    while x < W:
        seed=(seed*37+11)%101; bw=10+seed%14; bh=20+seed%38
        d.rectangle([x, ybase-bh, x+bw, ybase], fill=INK)
        for wy in range(ybase-bh+5, ybase-3, 7):
            for wx in range(x+3, x+bw-2, 5):
                if (wx+wy+seed+int(t*2))%3==0: d.rectangle([wx,wy,wx+1,wy+2], fill=YEL)
        x += bw+3
    bx=int(W*0.68)
    d.rectangle([bx, ybase-96, bx+11, ybase], fill=INK)
    for k in range(5): d.rectangle([bx-3, ybase-30-k*13, bx+14, ybase-28-k*13], fill=INK)
    d.rectangle([bx+5, ybase-110, bx+6, ybase-96], fill=INK)
    if int(t*2)%2==0: d.rectangle([bx+5, ybase-113, bx+6, ybase-111], fill=BRICK)

def ease(x): x=max(0,min(1,x)); return 1-(1-x)**3

def subtitle(d, zh, en, a):
    if a <= 0: return
    y0=H-74
    d.rectangle([8,y0,W-9,H-10], fill=INK)
    d.rectangle([8,y0,W-9,y0+1], fill=BRICK)
    text(d,(W//2,y0+20), zh, F11, PAPER, 'mm')
    text(d,(W//2,y0+44), en, F11, SAND, 'mm')

def header(d, title):
    d.rectangle([0,0,W,26], fill=PAPER); d.rectangle([0,26,W,27], fill=INK)
    logo(d,8,4,0) if False else None
    for j,row in enumerate(LOGO):
        for i,ch in enumerate(row):
            if ch in LCOL and i%1==0: pass
    # small logo 18px
    small = Image.new('RGB',(24,24),PAPER); sd=ImageDraw.Draw(small)
    for j,row in enumerate(LOGO):
        for i,ch in enumerate(row):
            if ch in LCOL: sd.point((i,j), fill=LCOL[ch])
    return small

# --------------- 場景 ---------------
def s_logo(img, d, t, dur):
    img.paste(CREAM, [0,0,W,H])
    sky(d, t, 150)
    skyline(d, 150, t)
    d.rectangle([0,150,W,154], fill=INK)
    k = 1 + int(ease(t/0.6)*3) if t < 0.6 else 4
    sz = 24*k
    logo(d, (W-sz)//2, 200 + (96-sz)//2, k)
    if t > 0.5:
        text(d,(W//2,330),'遊台北',F33,INK,'mm')
    if t > 0.8:
        text(d,(W//2,362),'YoTaipei',F11,BRICK,'mm')

def pin(d, x, y, col):
    shape=[".xxx.","xooox","xooox",".xox.","..x.."]
    for j,row in enumerate(shape):
        for i,ch in enumerate(row):
            c={'x':INK,'o':col}.get(ch)
            if c: d.rectangle([x-7+i*3, y-15+j*3, x-5+i*3, y-13+j*3], fill=c)
    d.rectangle([x-2,y-10,x,y-8], fill=PAPER)

def s_map(img, d, t, dur):
    img.paste(CREAM, [0,0,W,H])
    text(d,(12,12),'地圖  Map',F22,INK)
    box(d,10,44,W-14,H-90, fill=(233,228,206))
    # blocks
    for gx in range(14, W-14, 34):
        for gy in range(48, H-92, 34):
            d.rectangle([gx+4,gy+4,gx+26,gy+26], fill=(222,214,186))
    for gx in range(14, W-14, 34): d.rectangle([gx,46,gx+3,H-92], fill=PAPER)
    for gy in range(48, H-92, 34): d.rectangle([12,gy,W-16,gy+3], fill=PAPER)
    d.polygon([(12,300),(W-16,250),(W-16,262),(12,312)], fill=(150,200,225))  # 河
    d.rectangle([150,130,182,170], fill=(170,210,150))  # 公園
    pins=[(60,110,'牛肉麵',BRICK),(190,150,'咖啡',YEL),(110,220,'夜市',BRICK),(200,320,'博物館',BLUE),(70,350,'公園',GREEN)]
    for k,(x,y,l,c) in enumerate(pins):
        at = 0.2 + k*0.28
        if t > at:
            drop = int((1-ease((t-at)/0.25))*30)
            pin(d, x, y-drop, c)
            if t > at+0.25:
                tw = int(d.textlength(l, font=F11))
                d.rectangle([x+7,y-20,x+11+tw,y-7], fill=PAPER, outline=INK)
                text(d,(x+9,y-19),l,F11,INK)

def icon_toilet(d,x,y):
    d.rectangle([x+3,y,x+6,y+3],fill=INK); d.rectangle([x+2,y+5,x+7,y+12],fill=INK); d.rectangle([x+2,y+13,x+3,y+17],fill=INK); d.rectangle([x+6,y+13,x+7,y+17],fill=INK)
    d.rectangle([x+12,y,x+15,y+3],fill=BRICK); d.polygon([(x+13,y+5),(x+14,y+5),(x+18,y+13),(x+9,y+13)],fill=BRICK); d.rectangle([x+11,y+13,x+12,y+17],fill=BRICK); d.rectangle([x+15,y+13,x+16,y+17],fill=BRICK)
def icon_umb(d,x,y):
    d.pieslice([x,y,x+18,y+16],180,360,fill=BLUE); d.rectangle([x+8,y+8,x+9,y+17],fill=INK); d.rectangle([x+5,y+16,x+9,y+17],fill=INK)
def icon_train(d,x,y):
    d.rectangle([x+2,y,x+16,y+14],fill=INK); d.rectangle([x+4,y+2,x+14,y+7],fill=SKY2); d.rectangle([x+4,y+10,x+5,y+11],fill=YEL); d.rectangle([x+13,y+10,x+14,y+11],fill=YEL); d.rectangle([x+3,y+15,x+5,y+17],fill=INK); d.rectangle([x+13,y+15,x+15,y+17],fill=INK)

def s_util(img, d, t, dur):
    img.paste(CREAM, [0,0,W,H])
    text(d,(12,12),'便利  Essentials',F22,INK)
    cards=[(icon_toilet,'最近的公廁','Nearest toilet','180 m',GREEN),(icon_umb,'快下雨了','Rain soon','走地下街',BLUE),(icon_train,'捷運到站','MRT arriving','2:30',BRICK)]
    for k,(ic,zh,en,val,col) in enumerate(cards):
        at=0.15+k*0.45
        if t<at: continue
        off=int((1-ease((t-at)/0.35))*W)
        y=60+k*92
        box(d,14+off,y,W-18+off,y+72)
        d.rectangle([24+off,y+14,64+off,y+54], fill=CREAM, outline=INK)
        ic(d,35+off,y+25)
        text(d,(76+off,y+16),zh,F22,INK); text(d,(76+off,y+44),en,F11,MUTED)
        text(d,(W-28+off,y+48),val,F11,col,'ra')
    # 雨滴
    if t>0.6:
        for k in range(18):
            x=(k*53)%W; y=int((k*41 + t*220)%340)+40
            d.rectangle([x,y,x,y+4], fill=SKY1)

def face(d,x,y,skin,hair):
    d.rectangle([x,y,x+15,y+15], fill=skin); d.rectangle([x,y,x+15,y+4], fill=hair)
    d.rectangle([x+4,y+8,x+5,y+9], fill=INK); d.rectangle([x+10,y+8,x+11,y+9], fill=INK); d.rectangle([x+6,y+12,x+9,y+12], fill=INK)

def heart(d,x,y,col):
    for j,row in enumerate([".x.x.","xxxxx","xxxxx",".xxx.","..x.."]):
        for i,ch in enumerate(row):
            if ch=='x': d.rectangle([x+i*2,y+j*2,x+i*2+1,y+j*2+1], fill=col)

def s_posts(img, d, t, dur):
    img.paste(CREAM, [0,0,W,H])
    text(d,(12,12),'動態  Posts',F22,INK)
    posts=[(( 236,196,160),(60,40,30),'阿明','永康街這家牛肉麵必吃','Must-try beef noodles'),
           ((240,205,170),(30,30,30),'小芸','大稻埕夕陽好美','Sunset at Dadaocheng'),
           ((225,185,150),(90,60,40),'Ken','下雨就去地下街','Rainy? Go underground')]
    for k,(skin,hair,name,zh,en) in enumerate(posts):
        at=0.1+k*0.4
        if t<at: continue
        y=56+k*96 - int((1-ease((t-at)/0.3))*20)
        box(d,14,y,W-18,y+80)
        face(d,24,y+10,skin,hair)
        text(d,(48,y+10),name,F11,INK); text(d,(48,y+24),'@'+name.lower() if name.isascii() else '@taipei_'+str(k),F11,MUTED)
        n=int(len(zh)*ease((t-at)/0.6))
        text(d,(24,y+42),zh[:n],F11,INK)
        if t>at+0.6: text(d,(24,y+58),en,F11,MUTED)
        liked = t>at+0.8
        heart(d,W-44,y+58,BRICK if liked else MUTED)

def s_cta(img, d, t, dur):
    img.paste(CREAM, [0,0,W,H])
    sky(d, t+5, 150); skyline(d,150,t+5); d.rectangle([0,150,W,154], fill=INK)
    logo(d,(W-72)//2,178,3)
    text(d,(W//2,280),'遊台北',F33,INK,'mm')
    if t>0.3:
        box(d,40,308,W-44,340,fill=BRICK)
        text(d,(W//2-2,324),'yotp.huhm.cc',F22,PAPER,'mm')
    if t>0.6:
        text(d,(W//2,360),'Android・網頁版　免費',F11,INK,'mm')

SCENES=[s_logo,s_map,s_util,s_posts,s_cta]

def render(lines, durs, out):
    total=sum(durs); n=int(round(total*FPS))
    p=subprocess.Popen(['ffmpeg','-y','-loglevel','error','-f','rawvideo','-pix_fmt','rgb24','-s',f'{W*S}x{H*S}','-r',str(FPS),'-i','-',
        '-c:v','libx264','-preset','veryfast','-crf','16','-pix_fmt','yuv420p','-tune','animation',out], stdin=subprocess.PIPE)
    starts=[sum(durs[:i]) for i in range(len(durs))]
    for f in range(n):
        tt=f/FPS
        k=max(i for i in range(len(starts)) if starts[i]<=tt+1e-9)
        lt=tt-starts[k]
        img=Image.new('RGB',(W,H),CREAM); d=ImageDraw.Draw(img)
        SCENES[k](img,d,lt,durs[k])
        subtitle(d, lines[k]['zh'], lines[k]['en'], 1)
        # 場景切換：像素方塊轉場
        if lt < 0.2 and k>0:
            a=1-lt/0.2; step=8
            for yy in range(0,H,step):
                for xx in range(0,W,step):
                    if ((xx*7+yy*13)%97)/97 < a: d.rectangle([xx,yy,xx+step-1,yy+step-1], fill=INK)
        p.stdin.write(img.resize((W*S,H*S),Image.NEAREST).tobytes())
    p.stdin.close(); p.wait()

if __name__=='__main__':
    lines=json.load(open(sys.argv[1])); durs=[float(x) for x in sys.argv[2].split(',')]
    render(lines,durs,sys.argv[3])
