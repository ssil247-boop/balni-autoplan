#!/usr/bin/env python3
"""
Balni 오토플랜 v1.1 — 예상화면 미리보기 렌더러.

안경 HUD 는 실제 앱이 쓰는 `HudLayoutEngine` 좌표(테스트 `PreviewExportTest` 가 내보낸 JSON)를 그대로 그린다.
  · /workspace/downloads/balni-autoplan/hud_480_summary.json        (새 일정 + 오늘 목록)
  · /workspace/downloads/balni-autoplan/hud_480_keyword_alert.json  (키워드 알림)
  · /workspace/downloads/balni-autoplan/hud_480_detail.json         (상세)
폰 화면은 MainActivity 의 배치·색·문구를 그대로 흉내 낸다.

사용법: python3 tools/render_preview.py
결과:  /workspace/downloads/balni-autoplan/preview_phone_v1_1.png
       /workspace/downloads/balni-autoplan/preview_glasses_v1_1.png
"""
import json
import os
from PIL import Image, ImageDraw, ImageFont

BASE = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = "/workspace/downloads/balni-autoplan"
SANS = "/usr/share/fonts/pickle-hwp/NotoSansCJKkr-Regular.ttf"
MONO = "/usr/share/fonts/pickle-hwp/NotoSansMonoCJKkr-Regular.ttf"

# 앱 리소스(colors.xml)와 같은 색
BG = "#F7F8FA"
SURFACE = "#FFFFFF"
PRIMARY = "#0B7A3B"
PRIMARY_DARK = "#075C2C"
STOP = "#C62828"
TEXT = "#1B1D21"
DIM = "#6B7280"
DIVIDER = "#E5E7EB"
INPUT = "#F9FAFB"
HUD = {"BRIGHT": "#00FF66", "NORMAL": "#00CC52", "DIM": "#007A33"}

_font_cache = {}


def font(size, mono=False):
    key = (size, mono)
    if key not in _font_cache:
        _font_cache[key] = ImageFont.truetype(MONO if mono else SANS, max(8, int(size)))
    return _font_cache[key]


def rounded(d, xy, radius, fill=None, outline=None, width=1):
    d.rounded_rectangle(xy, radius=radius, fill=fill, outline=outline, width=width)


def text_w(d, text, fnt):
    return d.textlength(text, font=fnt)


def draw_bold(d, xy, text, fnt, fill):
    d.text(xy, text, font=fnt, fill=fill, stroke_width=1, stroke_fill=fill)


def wrap_to_width(d, text, fnt, max_w):
    """한글 위주 글을 폭에 맞춰 줄바꿈 (공백 우선, 없으면 글자 단위)."""
    lines = []
    for raw in str(text).split("\n"):
        if raw == "":
            lines.append("")
            continue
        cur = ""
        for ch in raw:
            cand = cur + ch
            if text_w(d, cand, fnt) <= max_w or not cur:
                cur = cand
            else:
                # 마지막 공백에서 자를 수 있으면 자른다
                sp = cur.rfind(" ")
                if sp > len(cur) // 2:
                    lines.append(cur[:sp])
                    cur = cur[sp + 1:] + ch
                else:
                    lines.append(cur)
                    cur = ch
        if cur:
            lines.append(cur)
    return lines


# ─────────────────────────────── 안경 HUD 480×640 ───────────────────────────────

def render_hud(frame_path, scale=2):
    with open(frame_path, encoding="utf-8") as f:
        frame = json.load(f)
    w, h = frame["width"] * scale, frame["height"] * scale
    img = Image.new("RGB", (w, h), "#000000")
    d = ImageDraw.Draw(img)
    for r in frame.get("rules", []):
        d.line([r["x1"] * scale, r["y1"] * scale, r["x2"] * scale, r["y2"] * scale],
               fill=HUD[r["shade"]], width=max(1, int(scale * 0.7)))
    for b in frame.get("boxes", []):
        rounded(d, [b["x"] * scale, b["y"] * scale,
                    (b["x"] + b["w"]) * scale, (b["y"] + b["h"]) * scale],
                radius=int(8 * scale), outline=HUD[b["shade"]], width=max(1, int(scale * 0.8)))
    for t in frame["texts"]:
        size = max(8, int(round(t["size"] * scale)))
        fnt = font(size, mono=True)
        x, y = t["x"] * scale, t["baseline"] * scale
        anchor = {"LEFT": "ls", "CENTER": "ms", "RIGHT": "rs"}[t["align"]]
        kw = {}
        if t["bold"]:
            kw["stroke_width"] = max(1, int(scale * 0.5))
            kw["stroke_fill"] = HUD[t["shade"]]
        # PIL 은 anchor 지원 시 y=baseline 에 맞춰 그린다
        d.text((x, y), t["text"], font=fnt, fill=HUD[t["shade"]], anchor=anchor, **kw)
    return img


def build_glasses_preview():
    summary = render_hud(os.path.join(OUT, "hud_480_summary.json"))
    keyword = render_hud(os.path.join(OUT, "hud_480_keyword_alert.json"))
    detail = render_hud(os.path.join(OUT, "hud_480_detail.json"))
    waiting = render_hud(os.path.join(OUT, "hud_480_waiting.json"))
    panels = [summary, keyword, detail, waiting]
    captions = [
        "① 새 일정 등록 + 오늘 등록 목록",
        "② 키워드 알림 (날짜·시간 없음)",
        "③ 길게 눌러 상세",
        "④ 대기 화면",
    ]
    pad, caption_h, gap, foot_h = 44, 118, 36, 56
    pw = max(p.width for p in panels)
    top_h = max(p.height for p in panels)
    W = pad * 2 + sum(p.width for p in panels) + gap * (len(panels) - 1)
    H = pad + caption_h + top_h + pad + foot_h
    img = Image.new("RGB", (W, H), "#101214")
    d = ImageDraw.Draw(img)
    cap = font(30)
    sub = font(21)
    dim = "#9AA3AE"
    draw_bold(d, (pad, 24), "Balni 오토플랜 v1.1 안경 HUD · 480×640 · #00FF66 on #000000 (실제 렌더 배율 ×2)", cap, "#FFFFFF")
    d.text((pad, 68), "방금 등록된 일정(날짜/시간/제목/매칭 키워드/장소) + 오늘 등록된 일정 목록 · 키워드 전용 알림 · 겹침 0건(자동 검사)",
           font=sub, fill=dim)
    top = pad + caption_h
    x = pad
    for panel, caption in zip(panels, captions):
        img.paste(panel, (x, top))
        d.rectangle([x - 2, top - 2, x + panel.width + 1, top + panel.height + 1], outline="#2A2F35")
        cw = text_w(d, caption, sub)
        d.text((x + (panel.width - cw) / 2, top - 40), caption, font=sub, fill="#D5DBE1")
        x += panel.width + gap
    d.text((pad, top + top_h + 20),
           "상태줄 y=60 (안경 OS 상단 바 회피) · 구분선과 글자 겹침 0건 · 키워드 알림은 일정 등록 없이 폰·안경에만 표시",
           font=sub, fill=dim)
    out = os.path.join(OUT, "preview_glasses_v1_1.png")
    img.save(out)
    return out


# ─────────────────────────────── 폰 화면 ───────────────────────────────

S = 2.75  # sp → px (1080 폭 기준)
OUTER = 36
CARD_W = 1080 - OUTER * 2
CARD_PAD = 44


def sp(v):
    return int(round(v * S))


class Card:
    """MainActivity 의 카드 하나를 흉내 내는 작은 캔버스."""

    def __init__(self, width=CARD_W):
        self.W = width
        self.img = Image.new("RGBA", (width, 5200), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)
        self.x = CARD_PAD
        self.right = width - CARD_PAD
        self.inner_w = self.right - self.x
        self.y = CARD_PAD

    def gap(self, px):
        self.y += px

    def title(self, text):
        fnt = font(sp(17))
        draw_bold(self.d, (self.x, self.y), text, fnt, TEXT)
        self.y += sp(17) * 1.55

    def label(self, text):
        self.y += 6
        self.d.text((self.x, self.y), text, font=font(sp(13)), fill=DIM)
        self.y += sp(13) * 1.5

    def text(self, text, size=14, color=TEXT, bold=False, line_h=1.35):
        fnt = font(sp(size))
        lines = wrap_to_width(self.d, text, fnt, self.inner_w)
        for line in lines:
            if bold:
                draw_bold(self.d, (self.x, self.y), line, fnt, color)
            else:
                self.d.text((self.x, self.y), line, font=fnt, fill=color)
            self.y += int(sp(size) * line_h)
        return len(lines)

    def note(self, text):
        self.y += 6
        self.text(text, size=12, color=DIM, line_h=1.4)

    def input(self, value, hint=False, multiline=True, lines_hint=2):
        self.y += 6
        h = (sp(14) * 2 + 40) if multiline else sp(14) + 44
        rounded(self.d, [self.x, self.y, self.right, self.y + h], radius=22, fill=INPUT, outline=DIVIDER)
        fnt = font(sp(14))
        color = DIM if hint else TEXT
        self.d.text((self.x + 24, self.y + 20), value, font=fnt, fill=color)
        self.y += h + 4

    def button(self, label, primary=False, danger=False, small=False):
        fnt = font(sp(12 if small else 14))
        h = 76 if small else 92
        tw = text_w(self.d, label, fnt)
        bx0, bx1 = self.x, self.right
        rounded(self.d, [bx0, self.y, bx1, self.y + h], radius=22,
                fill=(STOP if danger else PRIMARY) if (primary or danger) else SURFACE,
                outline=None if (primary or danger) else PRIMARY, width=2)
        color = "#FFFFFF" if (primary or danger) else PRIMARY
        self.d.text(((bx0 + bx1) / 2 - tw / 2, self.y + (h - sp(14)) / 2 - 4), label, font=fnt, fill=color)
        self.y += h + 12

    def two_buttons(self, left_label, right_label, left_primary=False, right_primary=True, small=True):
        fnt = font(sp(12 if small else 14))
        h = 72 if small else 88
        mid = (self.x + self.right) / 2
        gap = 14
        specs = [(self.x, mid - gap / 2, left_label, left_primary), (mid + gap / 2, self.right, right_label, right_primary)]
        for bx0, bx1, label, primary in specs:
            rounded(self.d, [bx0, self.y, bx1, self.y + h], radius=20,
                    fill=PRIMARY if primary else SURFACE, outline=None if primary else PRIMARY, width=2)
            tw = text_w(self.d, label, fnt)
            color = "#FFFFFF" if primary else PRIMARY
            self.d.text(((bx0 + bx1) / 2 - tw / 2, self.y + (h - sp(12)) / 2 - 4), label, font=fnt, fill=color)
        self.y += h + 12

    def switch_row(self, label, on):
        self.y += 4
        fnt = font(sp(15))
        draw_bold(self.d, (self.x, self.y), label, fnt, TEXT)
        tw, th = 110, 58
        sx = self.right - tw
        sy = self.y - 4
        rounded(self.d, [sx, sy, sx + tw, sy + th], radius=th // 2, fill=PRIMARY if on else "#E5E7EB")
        cx = sx + (tw - 29 if on else 29)
        self.d.ellipse([cx - 21, sy + 6, cx + 21, sy + th - 6], fill="#FFFFFF")
        self.y += th + 10

    def checkbox_row(self, label, checked, enabled=True):
        fnt = font(sp(14))
        box = 42
        bx, by = self.x, self.y + 4
        rounded(self.d, [bx, by, bx + box, by + box], radius=8,
                fill=PRIMARY if (checked and enabled) else (SURFACE if enabled else INPUT),
                outline=None if (checked and enabled) else (PRIMARY if enabled else DIVIDER), width=2)
        if checked and enabled:
            self.d.line([(bx + 9, by + 22), (bx + 18, by + 31), (bx + 33, by + 12)], fill="#FFFFFF", width=5)
        color = TEXT if enabled else "#9CA3AF"
        self.d.text((bx + box + 18, self.y), label, font=fnt, fill=color)
        self.y += box + 16

    def permission_row(self, label, color, button_label=None):
        self.y += 8
        fnt = font(sp(13))
        self.d.text((self.x, self.y + 8), label, font=fnt, fill=color)
        if button_label:
            bfnt = font(sp(12))
            bw = text_w(self.d, button_label, bfnt) + 44
            bh = 64
            bx = self.right - bw
            rounded(self.d, [bx, self.y, bx + bw, self.y + bh], radius=18, fill=SURFACE, outline=PRIMARY, width=2)
            self.d.text((bx + 22, self.y + (bh - sp(12)) / 2 - 4), button_label, font=bfnt, fill=PRIMARY)
            self.y += bh + 10
        else:
            self.y += sp(13) * 1.6

    def spinner(self, value):
        self.y += 6
        h = 138
        rounded(self.d, [self.x, self.y, self.right, self.y + h], radius=22, fill=INPUT, outline=DIVIDER)
        self.d.text((self.x + 24, self.y + (h - sp(14)) / 2 - 6), value, font=font(sp(14)), fill=TEXT)
        self.d.text((self.right - 52, self.y + (h - sp(14)) / 2 - 8), "▼", font=font(sp(12)), fill=DIM)
        self.y += h + 8

    def inner_card(self, draw_fn):
        """등록 내역·확인 대기 안의 작은 카드."""
        self.y += 10
        pad = 30
        sub = Card(self.inner_w)
        sub.x = pad
        sub.right = self.inner_w - pad
        sub.inner_w = sub.right - sub.x
        sub.y = pad
        draw_fn(sub)
        h = int(sub.y + pad)
        crop = sub.img.crop((0, 0, self.inner_w, h))
        bg = Image.new("RGBA", (self.inner_w, h), (0, 0, 0, 0))
        bd = ImageDraw.Draw(bg)
        rounded(bd, [0, 0, self.inner_w - 1, h - 1], radius=28, fill=INPUT, outline=DIVIDER)
        bg.alpha_composite(crop)
        self.img.paste(bg, (int(self.x), int(self.y)))
        self.y = int(self.y + h + 8)

    def finish(self):
        h = int(self.y + CARD_PAD)
        crop = self.img.crop((0, 0, self.W, h))
        bg = Image.new("RGBA", (self.W, h), (0, 0, 0, 0))
        bd = ImageDraw.Draw(bg)
        rounded(bd, [0, 0, self.W - 1, h - 1], radius=44, fill=SURFACE, outline=DIVIDER, width=2)
        bg.alpha_composite(crop)
        return bg.convert("RGB")


def history_item(card: Card, title, when, location, keyword, source, buttons=True, undone=False):
    def draw(c):
        c.text(title, size=15.5, color=(DIM if undone else TEXT), bold=True, line_h=1.3)
        c.text(when, size=12.5, color=PRIMARY_DARK)
        if location:
            c.text(location, size=12, color=DIM)
        c.text(keyword, size=12, color=DIM)
        c.text(source, size=12, color=DIM)
        if undone:
            c.y += 8
            c.text("실행취소됨 — 캘린더에서 지운 일정", size=12.5, color=STOP, bold=True)
        elif buttons:
            c.y += 8
            c.two_buttons("실행취소", "캘린더 열기")

    card.inner_card(draw)


def build_phone_preview():
    # 전체 높이 여유 있게 캔버스에 카드를 쌓는다
    canvas = Image.new("RGB", (1080, 9000), BG)
    d = ImageDraw.Draw(canvas)
    # 상태 바
    d.rectangle([0, 0, 1080, 68], fill=SURFACE)
    d.text((36, 18), "9:41", font=font(sp(10)), fill=TEXT)
    d.text((900, 18), "Wi-Fi  5G  ▮", font=font(sp(9)), fill=TEXT)

    y = 96
    # 헤더
    draw_bold(d, (OUTER, y), "Balni 오토플랜", font(sp(30)), TEXT)
    y += int(sp(30) * 1.45)
    d.text((OUTER, y), "카톡·문자 일정을 찾아 캘린더에 자동 등록 · 로키드 안경 HUD 알림", font=font(sp(13)), fill=DIM)
    y += int(sp(13) * 1.9)

    def place(card_img_h: int):
        nonlocal y
        return y

    def paste_card(card: Card):
        nonlocal y
        img = card.finish()
        canvas.paste(img, (OUTER, int(y)))
        y = int(y + img.height + 24)

    # ① 자동 감시 + 안경 연결 · 권한
    c = Card()
    c.title("자동 감시")
    c.text("● 자동 감시: 켜짐 — 알림을 읽어 일정·키워드를 찾습니다", size=14.5, color=PRIMARY, bold=True)
    c.y += 8
    c.button("자동 감시 중지", primary=False, danger=True)
    c.y += 12
    c.title("안경 연결 · 권한")
    c.text("● 안경 연결됨 (1대) · Glasses_7727", size=14.5, color=PRIMARY, bold=True)
    c.y += 6
    c.button("연결 중지", primary=True, danger=True)
    c.permission_row("캘린더 권한: 허용됨", PRIMARY)
    c.permission_row("알림 접근: 켜짐", PRIMARY)
    c.y += 8
    c.text("등록 완료 · 「치과 예약」 2026.12.19 (토) 15:00~16:00 · 안경 전송", size=12.5, color=DIM)
    c.note("안경은 블루투스 이름 Glasses_7727 로 페어링되어 있습니다. 안경의 Balni 오토플랜 앱을 켜면 자동으로 붙습니다.")
    paste_card(c)

    # ② 키워드 알림
    c = Card()
    c.title("키워드 알림")
    c.switch_row("키워드 알림", True)
    c.note("켜짐 — 포함 키워드에 맞는 알림이 오면 폰·안경으로 알려 줍니다. 날짜·시간이 있으면 캘린더에 등록하고, 없어도 키워드 알림만 보여 줍니다.")
    c.label("포함 키워드 (쉼표 · 하이픈 · 줄바꿈으로 여러 개)")
    c.input("생일, 약속, 모임, 예약")
    c.label("제외 키워드")
    c.input("광고, 홍보")
    c.note("포함 키워드가 맞는 알림이 오면 폰·안경으로 알려 줍니다. 날짜·시간이 있으면 캘린더에도 등록합니다. · 하이픈(-)은 키워드 구분자입니다.")
    c.button("설정 저장", primary=True)
    c.text("✓ 설정이 저장되었습니다", size=12.5, color=PRIMARY, bold=True)
    paste_card(c)

    # ③ 감시할 앱
    c = Card()
    c.title("감시할 앱")
    c.checkbox_row("카카오톡", True)
    c.checkbox_row("문자 (삼성 메시지 · 구글 메시지)", True)
    c.checkbox_row("네이버 캘린더", True)
    c.checkbox_row("네이버", True)
    c.checkbox_row("전체 앱 (모든 앱 알림)", False)
    c.y += 4
    c.text("감시 중: 카카오톡 · 문자 · 네이버 캘린더 · 네이버", size=12, color=PRIMARY_DARK)
    c.note("체크한 앱의 알림만 읽습니다. `전체 앱`을 켜면 모든 앱 알림에서 키워드·일정을 찾습니다. 기본값: 카카오톡 · 문자 · 네이버 캘린더 · 네이버.")
    c.button("설정 저장", primary=True)
    c.text("✓ 설정이 저장되었습니다", size=12.5, color=PRIMARY, bold=True)
    paste_card(c)

    # ④ 대상 캘린더
    c = Card()
    c.title("대상 캘린더")
    c.spinner("ssil247@gmail.com · 내 캘린더")
    c.note("쓰기 가능한 캘린더 3개 (ACCESS_LEVEL 500 이상) — 지금 대상: ssil247@gmail.com · 내 캘린더")
    c.button("캘린더 목록 새로고침", primary=False)
    c.button("설정 저장", primary=True)
    c.text("✓ 설정이 저장되었습니다", size=12.5, color=PRIMARY, bold=True)
    c.note("기기에 동기화된 쓰기 가능한 캘린더(ACCESS_LEVEL 500 이상)만 표시합니다 — 구글 캘린더, 삼성/로컬 캘린더 등. [캘린더 열기]는 네이버 캘린더 앱(com.nhn.android.calendar)이 있으면 그 앱을, 없으면 기본 캘린더 앱을 엽니다.")
    paste_card(c)

    # ⑤ 등록 방식
    c = Card()
    c.title("등록 방식")
    c.switch_row("자동 등록", True)
    c.note("켜짐 — 일정을 찾으면 선택한 캘린더에 바로 등록합니다.")
    paste_card(c)

    # ⑥ 직접 입력 · 공유 시트
    c = Card()
    c.title("직접 입력 · 공유 시트 테스트")
    c.input("내일 오후 3시 강남역에서 치과 예약 있어요")
    c.button("테스트 메시지 처리", primary=True)
    c.note("다른 앱에서 글을 공유 → Balni 오토플랜으로 보내도 같은 방식으로 처리됩니다.")
    paste_card(c)

    # ⑦ Gemini 무료 API 키 (선택)
    c = Card()
    c.title("Gemini 무료 API 키 (선택)")
    c.input("••••••••••••••••••••••••••••", multiline=False)
    c.note("본인 무료 Gemini API 키를 넣으면 모호한 문장(날짜 추정 등)만 Google Gemini로 보강합니다. 실패하면 온디바이스 결과로 폴백합니다. 키는 이 휴대폰에만 저장되며 소스·APK·저장소에 들어가지 않습니다. (무료 한도 내)")
    c.button("설정 저장", primary=True)
    c.text("✓ 설정이 저장되었습니다", size=12.5, color=PRIMARY, bold=True)
    paste_card(c)

    # ⑧ 등록 내역
    c = Card()
    c.title("등록 내역")
    c.text("총 4건 · 최근 4건 표시", size=12, color=DIM)
    history_item(c, "치과 예약", "2026.12.19 (토) 15:00~16:00", "장소: 강남역 3번 출구", "매칭 키워드: 예약",
                 "출처: 카카오톡 · 캘린더: ssil247@gmail.com · 내 캘린더")
    history_item(c, "병원 정기검진", "2026.12.25 (금) 10:30~11:30", "장소: 서울성모병원", "매칭 키워드: 예약",
                 "출처: 구글 메시지 · 캘린더: ssil247@gmail.com · 내 캘린더")
    history_item(c, "팀 회의", "2026.12.22 (화) 09:00~10:00", "장소: 본사 3층", "매칭 키워드: 모임",
                 "출처: 공유 시트 · 캘린더: ssil247@gmail.com · 내 캘린더")
    history_item(c, "어머니 생신 저녁", "2027.05.08 (토) 18:00~19:00", "장소: 우리집", "매칭 키워드: 생일",
                 "출처: 카카오톡 · 캘린더: ssil247@gmail.com · 내 캘린더", buttons=False, undone=True)
    paste_card(c)

    # ⑨ 앱 정보 · 업데이트
    c = Card()
    c.title("앱 정보 · 업데이트")
    c.text("최신 버전 사용 중 (v1.1)", size=14, color=TEXT)
    c.y += 8
    c.button("업데이트 확인 · 자동 펌업", primary=True)
    c.button("안경 자동 펌업", primary=False)
    c.checkbox_row("연결 시 안경 자동 펌업", True)
    c.y += 6
    c.text("v1.1 (versionCode 2) · 개인 개발·테스트용 빌드", size=12, color=DIM)
    c.note("릴리스의 sha256.txt 와 내려받은 APK 해시가 같을 때만 설치합니다. 수집한 메시지는 이 휴대폰에서 처리하며, Gemini 키를 넣은 경우 모호한 문장만 Google Gemini로 전송합니다.")
    paste_card(c)

    # ⑩ 후원 — ☕ 커피 한 잔 후원하기 (카카오페이)
    c = Card()
    c.title("☕ 커피 한 잔 후원하기")
    c.note("무료로 만든 Balni 오토플랜이 도움이 되었다면 커피 한 잔으로 응원해 주세요. 버튼을 누르면 1,000원 / 2,000원 중 고를 수 있고, 고른 금액은 카카오페이 화면에서 확인합니다. 버튼을 길게 누르면 후원 링크를 바꿀 수 있습니다.")
    c.text("후원 링크: https://qr.kakaopay.com/281006011000037244641399 (기본 카카오페이)", size=12, color=DIM)
    c.button("☕ 커피 한 잔 후원하기", primary=True)
    c.button("후원 링크 변경", primary=False, small=True)
    paste_card(c)

    y = int(y) + 20
    img = canvas.crop((0, 0, 1080, y))
    out = os.path.join(OUT, "preview_phone_v1_1.png")
    img.save(out)
    return out


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    print(build_phone_preview())
    print(build_glasses_preview())
