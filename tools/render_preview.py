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





# ═══════════════════════════ v1.2 심플 메인 + ⚙ 드롭다운 ═══════════════════════════

import math

V12_OUT_REPO = os.path.join(BASE, "screenshots")
V12_WATCH_SUMMARY = "감시: 앱 6개 · 메일 포함"
V12_WATCH_DETAIL = "감시 대상: 카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일"
V12_MENU = [("📋", "감시 목록 (앱·메일)"), ("⚙️", "권한 · 세부 설정"), ("🔄", "펌업 (업데이트)"), ("☕", "후원하기")]


def _gear(d, cx, cy, r, color, hole):
    """톱니바퀴 아이콘 — ic_settings.xml 흉내"""
    for i in range(8):
        ang = math.pi * i / 4
        x1, y1 = cx + math.cos(ang) * (r * 0.82), cy + math.sin(ang) * (r * 0.82)
        x2, y2 = cx + math.cos(ang) * (r * 1.32), cy + math.sin(ang) * (r * 1.32)
        d.line([x1, y1, x2, y2], fill=color, width=max(4, int(r * 0.42)))
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color)
    hr = r * 0.44
    d.ellipse([cx - hr, cy - hr, cx + hr, cy + hr], fill=hole)


def _arrow_back(d, cx, cy, size, color):
    d.line([cx + size * 0.55, cy, cx - size * 0.45, cy], fill=color, width=6)
    d.line([cx - size * 0.05, cy - size * 0.5, cx - size * 0.55, cy, cx - size * 0.05, cy + size * 0.5], fill=color, width=6)


def _emoji_img(ch, size):
    """NotoColorEmoji 로 그린 이모지를 size 로 줄여 RGBA 이미지로 돌려준다."""
    try:
        f = ImageFont.truetype("/usr/share/fonts/truetype/noto/NotoColorEmoji.ttf", 109)
        canvas = Image.new("RGBA", (170, 170), (0, 0, 0, 0))
        ImageDraw.Draw(canvas).text((14, 10), ch, font=f, embedded_color=True)
        bbox = canvas.getbbox()
        if bbox is None:
            return None
        return canvas.crop(bbox).resize((size, size), Image.LANCZOS)
    except Exception:
        return None


def _v12_outline_btn(d, x, y, w, h, label, size=32, color=PRIMARY, radius=22):
    rounded(d, [x, y, x + w, y + h], radius=radius, fill=SURFACE, outline=color, width=2)
    fnt = font(size)
    tw = d.textlength(label, font=fnt)
    d.text((x + (w - tw) / 2, y + (h - size) / 2 - 2), label, font=fnt, fill=color)


def _v12_fill_btn(d, x, y, w, h, label, fill, size=34, color="#FFFFFF", radius=24):
    rounded(d, [x, y, x + w, y + h], radius=radius, fill=fill)
    fnt = font(size)
    tw = d.textlength(label, font=fnt)
    d.text((x + (w - tw) / 2, y + (h - size) / 2 - 2), label, font=fnt, fill=color)


def _v12_checkbox(d, x, y, label, checked=True):
    fnt = font(sp(14))
    box = 42
    bx, by = x, y + 4
    rounded(d, [bx, by, bx + box, by + box], radius=8,
            fill=PRIMARY if checked else SURFACE,
            outline=PRIMARY if checked else DIVIDER, width=2)
    if checked:
        d.line([(bx + 9, by + 22), (bx + 18, by + 31), (bx + 33, by + 12)], fill="#FFFFFF", width=5)
    d.text((bx + box + 18, y), label, font=fnt, fill=TEXT)
    return y + box + 16


def _v12_inner_card(canvas, d, x, y, w, lines, buttons=None):
    """감지된 일정 카드 안쪽 작은 카드 — 줄 목록 + (선택) 버튼 두 개."""
    pad = 30
    fnts = []
    heights = []
    for text, size, color, bold in lines:
        f = font(sp(size))
        wrapped = wrap_to_width(d, text, f, w - pad * 2)
        fnts.append((wrapped, f, color, bold))
        heights.append((int(sp(size) * 1.38) * len(wrapped)))
    h = pad + sum(heights) + (pad + 76 if buttons else pad)
    rounded(d, [x, y, x + w, y + h], radius=28, fill=INPUT, outline=DIVIDER)
    cy = y + pad
    for (wrapped, f, color, bold), hh in zip(fnts, heights):
        for ln in wrapped:
            if bold:
                draw_bold(d, (x + pad, cy), ln, f, color)
            else:
                d.text((x + pad, cy), ln, font=f, fill=color)
            cy += int(sp(13) * 1.38) if f else 30
        # 마지막 줄 높이는 대략 맞춘다
        cy = y + pad + sum(hh0 for hh0 in heights[:fnts.index((wrapped, f, color, bold)) + 1])
    if buttons:
        by = y + h - pad - 68
        bw = (w - pad * 2 - 14) / 2
        _v12_outline_btn(d, x + pad, by, bw, 68, buttons[0], size=28, radius=18)
        _v12_fill_btn(d, x + pad + bw + 14, by, bw, 68, buttons[1], PRIMARY, size=28, radius=18)
    return y + h + 10


def _draw_v12_main():
    """v1.2 심플 메인 — 헤더(⚙) · 자동 감시 + 감시 요약 1줄 · 감지된 일정. (img, ⚙ 좌표)"""
    W = 1080
    pad = 36
    img = Image.new("RGB", (W, 4600), BG)
    d = ImageDraw.Draw(img)

    # 상태 바
    d.rectangle([0, 0, W, 64], fill=SURFACE)
    d.text((36, 18), "9:41", font=font(28), fill=TEXT)
    d.text((W - 190, 18), "Wi-Fi  5G  ▮", font=font(26), fill=TEXT)

    # 헤더: Balni 오토플랜 + 한 줄 상태 + 우측 상단 ⚙
    hy = 86
    draw_bold(d, (pad, hy), "Balni 오토플랜", font(62), TEXT)
    d.text((pad, hy + 84), "● 감시 중 · 앱 6개 · 메일 포함", font=font(33), fill=PRIMARY)
    gb = 112
    gx0, gy0 = W - pad - gb, hy + 6
    rounded(d, [gx0, gy0, gx0 + gb, gy0 + gb], radius=26, fill=SURFACE, outline=DIVIDER, width=2)
    _gear(d, gx0 + gb / 2, gy0 + gb / 2, 28, PRIMARY, SURFACE)
    y = hy + 84 + 46 + 26

    cx = pad + 34
    cw = W - 2 * (pad + 34)

    def card(y0, h):
        rounded(d, [pad, y0, W - pad, y0 + h], radius=28, fill=SURFACE, outline=DIVIDER)

    # ① 자동 감시
    note_text = ("메일 알림(네이버 메일 · 지메일)은 제목·본문에서 날짜·시간·장소와 예약·마감 키워드를 찾고, "
                 "광고·프로모션·요약·인증 알림은 건너뜁니다. 감시 목록·권한·설정은 오른쪽 위 설정 버튼에 있습니다.")
    note_lines = wrap_to_width(d, note_text, font(30), cw)
    detail_lines = wrap_to_width(d, V12_WATCH_DETAIL, font(29), cw)
    ch = 34 + 44 + 8 + 40 + 18 + 118 + 18 + 62 + 12 + len(detail_lines) * 40 + 16 + 34 + len(note_lines) * 40 + 34
    card(y, ch)
    cy = y + 34
    draw_bold(d, (cx, cy), "자동 감시", font(46), TEXT)
    cy += 54
    draw_bold(d, (cx, cy), "● 자동 감시: 켜짐 — 알림을 읽어 일정·키워드를 찾습니다", font(38), PRIMARY)
    cy += 40 + 18
    _v12_fill_btn(d, cx, cy, cw, 118, "자동 감시 중지", STOP, size=38)
    cy += 118 + 18
    rounded(d, [cx, cy, cx + cw, cy + 62], radius=20, fill=IMPUT_FIX, outline=DIVIDER)
    d.text((cx + 20, cy + 14), V12_WATCH_SUMMARY, font=font(34), fill=PRIMARY_DARK)
    cy += 62 + 12
    for ln in detail_lines:
        d.text((cx, cy), ln, font=font(29), fill=DIM)
        cy += 40
    cy += 16
    d.text((cx, cy), "등록 완료 · 「치과 예약」 2026.12.19 (토) 15:00~16:00 · 안경 전송", font=font(30), fill=DIM)
    cy += 34 + 8
    for ln in note_lines:
        d.text((cx, cy), ln, font=font(30), fill=DIM)
        cy += 40
    y += ch + 28

    # ② 감지된 일정
    inner_x = cx + 29
    inner_w = cw - 58
    pending_lines = [
        ("미용실 예약", 15.5, TEXT, True),
        ("2026.12.23 (수) 11:00~12:00", 12.5, PRIMARY_DARK, False),
        ("매칭 키워드: 예약", 12, DIM, False),
        ("장소: 서울 강남구", 12, DIM, False),
        ("출처: 네이버 메일", 12, DIM, False),
    ]
    hist1_lines = [
        ("치과 예약", 15.5, TEXT, True),
        ("2026.12.19 (토) 15:00~16:00", 12.5, PRIMARY_DARK, False),
        ("장소: 강남역 3번 출구", 12, DIM, False),
        ("매칭 키워드: 예약", 12, DIM, False),
        ("출처: 카카오톡 · 캘린더: ssil247@gmail.com · 내 캘린더", 12, DIM, False),
    ]
    hist2_lines = [
        ("○○호텔 예약 확정", 15.5, TEXT, True),
        ("2026.12.22 (화) 14:00~15:00", 12.5, PRIMARY_DARK, False),
        ("매칭 키워드: 예약", 12, DIM, False),
        ("출처: 지메일 · 캘린더: ssil247@gmail.com · 내 캘린더", 12, DIM, False),
    ]

    # 높이를 미리 계산한다
    def inner_h(lines, buttons):
        total = 30
        for text, size, _, _ in lines:
            total += int(sp(size) * 1.38) * len(wrap_to_width(d, text, font(sp(size)), inner_w - 60))
        total += 30
        if buttons:
            total += 76
        return total

    h_pending = inner_h(pending_lines, True)
    h_hist1 = inner_h(hist1_lines, True)
    h_hist2 = inner_h(hist2_lines, True)
    ch2 = 34 + 44 + 8 + 34 + 8 + 44 + 10 + h_pending + 12 + 44 + 10 + h_hist1 + 10 + h_hist2 + 16 + 34
    card(y, ch2)
    cy = y + 34
    draw_bold(d, (cx, cy), "감지된 일정", font(46), TEXT)
    cy += 54
    d.text((cx, cy), "확인 대기 1건 · 등록 내역 2건 · 감시 앱 6개 · 메일 포함", font=font(30), fill=DIM)
    cy += 34 + 8
    draw_bold(d, (cx, cy), "확인 대기 (1)", font(36), PRIMARY)
    cy += 44 + 10
    cy = _v12_inner_card_wrap(d, inner_x, cy, inner_w, pending_lines, ("무시", "등록")) + 12
    draw_bold(d, (cx, cy), "등록 내역 (최근 2건)", font(36), TEXT)
    cy += 44 + 10
    cy = _v12_inner_card_wrap(d, inner_x, cy, inner_w, hist1_lines, ("실행취소", "캘린더 열기")) + 10
    cy = _v12_inner_card_wrap(d, inner_x, cy, inner_w, hist2_lines, ("실행취소", "캘린더 열기")) + 16
    y += ch2 + 24

    img = img.crop((0, 0, W, int(y)))
    return img, (gx0, gy0, gb)


IMPUT_FIX = "#F9FAFB"


def _v12_inner_card_wrap(d, x, y, w, lines, buttons=None):
    pad = 30
    total = pad
    measured = []
    for text, size, color, bold in lines:
        f = font(sp(size))
        wrapped = wrap_to_width(d, text, f, w - pad * 2)
        step = int(sp(size) * 1.42)
        measured.append((wrapped, f, color, bold, step))
        total += step * len(wrapped)
    total += pad + (76 if buttons else 0)
    rounded(d, [x, y, x + w, y + total], radius=28, fill=INPUT, outline=DIVIDER)
    cy = y + pad
    for wrapped, f, color, bold, step in measured:
        for ln in wrapped:
            if bold:
                draw_bold(d, (x + pad, cy), ln, f, color)
            else:
                d.text((x + pad, cy), ln, font=f, fill=color)
            cy += step
    if buttons:
        by = y + total - pad - 68
        bw = (w - pad * 2 - 14) / 2
        _v12_outline_btn(d, x + pad, by, bw, 68, buttons[0], size=28, radius=18)
        _v12_fill_btn(d, x + pad + bw + 14, by, bw, 68, buttons[1], PRIMARY, size=28, radius=18)
    return y + total


def _draw_v12_popup_over_main():
    """v1.2 메인 위에 ⚙ 드롭다운 팝업 4줄을 띄운 합성 화면."""
    from PIL import ImageFilter

    main_img, (gx0, gy0, gb) = _draw_v12_main()
    W, H = main_img.size
    img = main_img.convert("RGBA")

    pw, rh, pad_v = 660, 138, 16
    ph = pad_v * 2 + rh * 4
    right = W - 36
    left = right - pw
    top = gy0 + gb + 16

    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle([left, top + 12, left + pw, top + 12 + ph], radius=40, fill=(0, 0, 0, 72))
    shadow = shadow.filter(ImageFilter.GaussianBlur(18))
    img = Image.alpha_composite(img, shadow)

    d = ImageDraw.Draw(img)
    rounded(d, [left, top, left + pw, top + ph], radius=40, fill=SURFACE)
    d.rounded_rectangle([left, top, left + pw, top + ph], radius=40, outline="#ECEFF1", width=2)

    f_row = font(40)
    for i, (emoji, label) in enumerate(V12_MENU):
        ry = top + pad_v + i * rh
        mid = ry + rh / 2
        em = _emoji_img(emoji, 46)
        tx = left + 46
        if em is not None:
            img.paste(em, (int(tx), int(mid - 23)), em)
        tx += 46 + 24
        d.text((tx, mid - 26), label, font=f_row, fill=TEXT)
    return img.convert("RGB")


def _draw_v12_watch_screen():
    """SettingsActivity PANEL_WATCH — 📋 감시 목록 (앱·메일) 화면."""
    W = 1080
    pad = 36
    img = Image.new("RGB", (W, 3200), BG)
    d = ImageDraw.Draw(img)

    d.rectangle([0, 0, W, 64], fill=SURFACE)
    d.text((36, 18), "9:41", font=font(28), fill=TEXT)
    d.text((W - 190, 18), "Wi-Fi  5G  ▮", font=font(26), fill=TEXT)

    hy = 82
    bb = 104
    rounded(d, [pad, hy, pad + bb, hy + bb], radius=24, fill=SURFACE, outline=DIVIDER, width=2)
    _arrow_back(d, pad + bb / 2, hy + bb / 2, 40, TEXT)
    em = _emoji_img("📋", 54)
    tx = pad + bb + 26
    if em is not None:
        img.paste(em, (int(tx), int(hy + bb / 2 - 27)), em)
    d.text((tx + 66, hy + 20), "감시 목록 (앱·메일)", font=font(48), fill=TEXT)

    y = hy + bb + 26
    cx = pad + 34
    cw = W - 2 * (pad + 34)
    items = [
        ("카카오톡", True),
        ("문자 (삼성 메시지 · 구글 메시지)", True),
        ("네이버 캘린더", True),
        ("네이버", True),
        ("네이버 메일 (com.nhn.android.mail)", True),
        ("지메일 (Gmail · com.google.android.gm)", True),
        ("전체 앱 (모든 앱 알림)", False),
    ]
    note1 = ("체크한 앱의 알림만 읽습니다. `전체 앱`을 켜면 모든 앱 알림에서 키워드·일정을 찾습니다. "
             "기본값: 카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일.")
    note2 = ("메일 알림은 제목·본문에서 날짜·시간·장소와 예약/마감 키워드를 찾습니다. 광고·프로모션(쿠폰·할인·특가·수신거부 …)·"
             "요약·인증·보안 알림은 건너뛰고, 같은 메일 알림이 10분 안에 다시 오면 한 번만 처리합니다.")
    n1 = wrap_to_width(d, note1, font(sp(12)), cw)
    n2 = wrap_to_width(d, note2, font(sp(12)), cw)
    total_h = 34 + 46 + 16 + len(items) * (42 + 16) + 4 + 40 + 16 + len(n1) * 40 + len(n2) * 40 + 16 + 92 + 10 + 40 + 34
    rounded(d, [pad, y, W - pad, y + total_h], radius=28, fill=SURFACE, outline=DIVIDER)
    cy = y + 34
    draw_bold(d, (cx, cy), "감시 목록 (앱 · 메일)", font(46), TEXT)
    cy += 46 + 16
    for label, checked in items:
        cy = _v12_checkbox(d, cx, cy, label, checked)
    cy += 4
    watch_lines = wrap_to_width(d, "감시 중: 카카오톡 · 문자 · 네이버 캘린더 · 네이버 · 네이버 메일 · 지메일 · 앱 6개 · 메일 포함",
                                font(sp(12)), cw)
    for ln in watch_lines:
        d.text((cx, cy), ln, font=font(sp(12)), fill=PRIMARY_DARK)
        cy += 38
    cy += 16
    for ln in n1:
        d.text((cx, cy), ln, font=font(sp(12)), fill=DIM)
        cy += 38
    cy += 8
    for ln in n2:
        d.text((cx, cy), ln, font=font(sp(12)), fill=DIM)
        cy += 38
    cy += 16
    _v12_fill_btn(d, cx, cy, cw, 92, "설정 저장", PRIMARY, size=34, radius=22)
    cy += 92 + 12
    draw_bold(d, (cx, cy), "✓ 설정이 저장되었습니다", font(sp(12.5)), PRIMARY)
    cy += 34 + 34

    img = img.crop((0, 0, W, int(y + total_h + 24)))
    return img


def build_v12_main_preview():
    img, _ = _draw_v12_main()
    out = os.path.join(OUT, "preview_phone_v1_2_main.png")
    img.save(out)
    os.makedirs(V12_OUT_REPO, exist_ok=True)
    img.save(os.path.join(V12_OUT_REPO, "preview_phone_v1_2_main.png"))
    return out


def build_v12_settings_preview():
    left_img = _draw_v12_popup_over_main()
    right_img = _draw_v12_watch_screen()
    pad, caption_h, gap = 36, 104, 36
    W = pad * 2 + left_img.width + gap + right_img.width
    top = pad + caption_h
    H = top + max(left_img.height, right_img.height) + pad + 58
    img = Image.new("RGB", (W, H), "#101214")
    d = ImageDraw.Draw(img)
    d.text((pad, 20), "Balni 오토플랜 v1.2 — 설정 드롭다운 4줄 · 감시 목록 (앱·메일)", font=font(30), fill="#FFFFFF")
    d.text((pad, 64),
           "왼쪽: 메인 우측 상단 톱니(설정) 버튼을 누르면 뜨는 둥근 흰색 팝업(감시 목록 · 권한 · 세부 설정 · 펌업 · 후원하기)  ·  "
           "오른쪽: 감시 목록 화면(네이버 메일 · 지메일 추가)",
           font=font(22), fill="#9AA3AE")
    img.paste(left_img, (pad, top))
    rx = pad + left_img.width + gap
    img.paste(right_img, (rx, top))
    d.rectangle([pad - 2, top - 2, pad + left_img.width + 1, top + left_img.height + 1], outline="#2A2F35")
    d.rectangle([rx - 2, top - 2, rx + right_img.width + 1, top + right_img.height + 1], outline="#2A2F35")
    d.text((pad, H - 44),
           "메인 요약 1줄: 감시: 앱 6개 · 메일 포함  —  메일 감시 추가 · 광고/프로모션/요약/인증 필터 · 예약/마감 키워드",
           font=font(22), fill="#9AA3AE")
    out = os.path.join(OUT, "preview_phone_v1_2_settings.png")
    img.save(out)
    os.makedirs(V12_OUT_REPO, exist_ok=True)
    img.save(os.path.join(V12_OUT_REPO, "preview_phone_v1_2_settings.png"))
    return out


# ═══════════════════════════ v1.3 펌업 패널 · 비밀번호 게이트 ═══════════════════════════

V13_AUTO_STATUS = ("● 자동 펌업: 항상 켜짐 (모든 Balni 앱 공통) — 연결된 안경에는 받아 둔 최신 앱을 자동 전송하고, "
                   "새 펌업 다운로드는 비밀번호를 입력하면 시작합니다.")
V13_GATE_NOTE = ("v1.3 — 폰·안경 펌업 다운로드를 시작할 때는 4자리 비밀번호를 입력해야 합니다"
                 "(매번 공란 · 숫자 마스킹 · 자동채우기/저장 없음 · 솔트+SHA-256 해시로만 검증). "
                 "틀리면 내려받지 않고, 자동 펌업은 이미 받아 둔 APK 만 자동 전송합니다.")


def _draw_v13_update_panel():
    """SettingsActivity PANEL_UPDATE — 🔄 펌업 (업데이트) 화면."""
    W = 1080
    pad = 36
    img = Image.new("RGB", (W, 3000), BG)
    d = ImageDraw.Draw(img)

    d.rectangle([0, 0, W, 64], fill=SURFACE)
    d.text((36, 18), "9:41", font=font(28), fill=TEXT)
    d.text((W - 190, 18), "Wi-Fi  5G  ▮", font=font(26), fill=TEXT)

    hy = 82
    bb = 104
    rounded(d, [pad, hy, pad + bb, hy + bb], radius=24, fill=SURFACE, outline=DIVIDER, width=2)
    _arrow_back(d, pad + bb / 2, hy + bb / 2, 40, TEXT)
    em = _emoji_img("🔄", 54)
    tx = pad + bb + 26
    if em is not None:
        img.paste(em, (int(tx), int(hy + bb / 2 - 27)), em)
    d.text((tx + 66, hy + 20), "펌업 (업데이트)", font=font(48), fill=TEXT)

    y = hy + bb + 26
    cx = pad + 34
    cw = W - 2 * (pad + 34)

    note1 = wrap_to_width(d, V13_GATE_NOTE, font(sp(12)), cw)
    note2 = wrap_to_width(d, "릴리스의 sha256.txt 와 내려받은 APK 해시가 같을 때만 설치합니다. "
                                "새 버전이 있으면 메인 화면 맨 위 배너로도 알려 줍니다.", font(sp(12)), cw)
    auto_lines = wrap_to_width(d, V13_AUTO_STATUS, font(sp(13)), cw)
    total_h = (34 + 46 + 14 + 40 + 16 + 92 + 12 + 92 + 16 + len(auto_lines) * 42 + 16 + 40 + 12
               + len(note1) * 38 + 8 + len(note2) * 38 + 34)
    rounded(d, [pad, y, W - pad, y + total_h], radius=28, fill=SURFACE, outline=DIVIDER)
    cy = y + 34
    draw_bold(d, (cx, cy), "앱 정보 · 업데이트", font(46), TEXT)
    cy += 46 + 14
    d.text((cx, cy), "최신 버전 사용 중 (v1.3)", font=font(sp(14)), fill=TEXT)
    cy += 40 + 16
    _v12_fill_btn(d, cx, cy, cw, 92, "업데이트 확인 · 자동 펌업", PRIMARY, size=34, radius=22)
    cy += 92 + 12
    _v12_outline_btn(d, cx, cy, cw, 92, "안경 자동 펌업", size=34, radius=22)
    cy += 92 + 16
    for ln in auto_lines:
        draw_bold(d, (cx, cy), ln, font(sp(13)), PRIMARY_DARK)
        cy += 42
    cy += 16
    d.text((cx, cy), "v1.3 (versionCode 4) · 개인 개발·테스트용 빌드", font=font(sp(12)), fill=DIM)
    cy += 40 + 12
    for ln in note1:
        d.text((cx, cy), ln, font=font(sp(12)), fill=DIM)
        cy += 38
    cy += 8
    for ln in note2:
        d.text((cx, cy), ln, font=font(sp(12)), fill=DIM)
        cy += 38

    img = img.crop((0, 0, W, int(y + total_h + 24)))
    return img


def _draw_v13_password_dialog_over(panel_img):
    """위 펌업 화면 위에 펌업 비밀번호 다이얼로그를 띄운 합성 화면."""
    from PIL import ImageFilter

    W, H = panel_img.size
    img = panel_img.convert("RGBA")
    dim = Image.new("RGBA", img.size, (0, 0, 0, 140))
    img = Image.alpha_composite(img, dim)

    dw = 860
    dh = 600
    left = (W - dw) // 2
    top = 470
    shadow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    sd = ImageDraw.Draw(shadow)
    sd.rounded_rectangle([left, top + 14, left + dw, top + dh + 14], radius=36, fill=(0, 0, 0, 90))
    shadow = shadow.filter(ImageFilter.GaussianBlur(18))
    img = Image.alpha_composite(img, shadow)

    d = ImageDraw.Draw(img)
    rounded(d, [left, top, left + dw, top + dh], radius=36, fill=SURFACE)
    draw_bold(d, (left + 44, top + 38), "펌업 비밀번호", font(42), TEXT)
    d.text((left + 44, top + 120), "펌업 다운로드를 시작하려면 4자리 비밀번호를 입력하세요.", font=font(28), fill=TEXT)
    # 입력란 — 4자리 숫자 마스킹(numberPassword), 매번 공란에서 시작
    fld = [left + 44, top + 190, left + dw - 44, top + 300]
    rounded(d, fld, radius=14, outline=PRIMARY, width=3)
    d.text((left + 68, top + 228), "비밀번호 입력", font=font(30), fill=DIM)
    # 마스킹 예: 입력 중인 4자리 자리 표시
    d.text((fld[2] - 28, top + 220), "● ● ● ●", font=font(30), fill=TEXT, anchor="ra")
    # 버튼
    d.line([left, top + dh - 120, left + dw, top + dh - 120], fill=DIVIDER, width=2)
    d.text((left + dw - 330, top + dh - 82), "취소", font=font(34), fill=DIM)
    draw_bold(d, (left + dw - 130, top + dh - 82), "확인", font(34), PRIMARY)
    return img.convert("RGB")


def build_v13_update_preview():
    panel = _draw_v13_update_panel()
    dialog = _draw_v13_password_dialog_over(panel)
    pad, caption_h, gap = 36, 104, 36
    W = pad * 2 + panel.width + gap + dialog.width
    top = pad + caption_h
    H = top + max(panel.height, dialog.height) + pad + 58
    img = Image.new("RGB", (W, H), "#101214")
    d = ImageDraw.Draw(img)
    d.text((pad, 20), "Balni 오토플랜 v1.3 — 펌업 (업데이트) · 자동 펌업 항상 켜짐 · 펌업 다운로드 비밀번호 게이트", font=font(30), fill="#FFFFFF")
    d.text((pad, 64),
           "왼쪽: 펌업 화면(자동 펌업 항상 켜짐 상태 표시)  ·  "
           "오른쪽: 폰 업데이트·안경 펌업 다운로드 전 4자리 비밀번호 입력 다이얼로그(매번 공란 · 숫자 마스킹 · 자동채우기 없음)",
           font=font(22), fill="#9AA3AE")
    img.paste(panel, (pad, top))
    rx = pad + panel.width + gap
    img.paste(dialog, (rx, top))
    d.rectangle([pad - 2, top - 2, pad + panel.width + 1, top + panel.height + 1], outline="#2A2F35")
    d.rectangle([rx - 2, top - 2, rx + dialog.width + 1, top + dialog.height + 1], outline="#2A2F35")
    d.text((pad, H - 44),
           "설정 크래시 수정: 톱니(설정) 드롭다운 → SettingsActivity 열림 · 감시 목록 기존 항목 보존 + 메일 두 개 추가 · 비번은 솔트+SHA-256 해시로만 검증",
           font=font(22), fill="#9AA3AE")
    out = os.path.join(OUT, "preview_phone_v1_3_update.png")
    img.save(out)
    os.makedirs(V12_OUT_REPO, exist_ok=True)
    img.save(os.path.join(V12_OUT_REPO, "preview_phone_v1_3_update.png"))
    return out


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    print(build_phone_preview())
    print(build_glasses_preview())
    print(build_v12_main_preview())
    print(build_v12_settings_preview())
    print(build_v13_update_preview())
