'use no memo';
import React from 'react';
import { FlexWidget, SvgWidget, TextWidget } from 'react-native-android-widget';

// Yumurta zamanlayıcı: bir süreye basınca Saat uygulamasında gerçek zamanlayıcı başlar
// (plugins/withClockTimer.js -> TimerActivity). Süreler buzdolabından çıkmış büyük boy yumurta içindir.
// hot: yumurta kaynar suya atılınca başlat. cold: soğuk sudan, su kaynayınca başlat.

type Hex = `#${string}`;
type Palette = { ground: Hex; ink: Hex; soft: Hex; box: Hex; accent: Hex; onAccent: Hex; white: Hex };

const PALETTES: Record<'light' | 'dark', Palette> = {
  light: { ground: '#FFF6E3', ink: '#2B1F0E', soft: '#6B5838', box: '#F3E3BE', accent: '#E98A15', onAccent: '#2B1F0E', white: '#FFFFFF' },
  dark: { ground: '#261D10', ink: '#FFF3DD', soft: '#D3C3A4', box: '#3A2D18', accent: '#F2A33A', onAccent: '#261D10', white: '#F4EEE2' },
};

type Egg = { id: string; name: string; short: string; hot: number; cold: number; yolk: string[]; drip?: boolean };

// Süreler saniye cinsinden.
export const EGGS: Egg[] = [
  { id: 'rafadan', name: 'Rafadan', short: 'Rafadan', hot: 330, cold: 240, yolk: ['#FFB21A'], drip: true },
  { id: 'kayisi', name: 'Kayısı', short: 'Kayısı', hot: 405, cold: 360, yolk: ['#F7A21B', '#E2700C'] },
  { id: 'surulebilir', name: 'Sürülebilir', short: 'Sürülür', hot: 480, cold: 420, yolk: ['#F6C54A', '#EFA12A'] },
  { id: 'kati', name: 'Katı', short: 'Katı', hot: 660, cold: 600, yolk: ['#F5D978'] },
];

const MODES = { hot: 'Kaynar', cold: 'Soğuk' } as const;
type Mode = keyof typeof MODES;

const fmt = (s: number) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
const timerUri = (s: number, label: string) => `ozkanwidgets://timer?s=${s}&m=${encodeURIComponent(label)}`;
// Kaba yazı genişliği tahmini (dp): harf başına ~0.56 x font boyu.
const textWidth = (t: string, size: number) => t.length * 0.56 * size;

// Kesik yumurta: beyazı ve kıvamına göre çizilmiş sarısı.
const eggSvg = (e: Egg, p: Palette) =>
  `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48">` +
  `<path d="M24 4c9 0 16 14 16 25a16 16 0 0 1-32 0C8 18 15 4 24 4z" fill="${p.white}"/>` +
  `<circle cx="24" cy="29" r="9.5" fill="${e.yolk[0]}"/>` +
  (e.yolk[1] ? `<circle cx="24" cy="29" r="5.5" fill="${e.yolk[1]}"/>` : '') +
  (e.drip ? `<path d="M17 32Q18 41 21 41.5Q23.5 42 24 37Q25.5 42.5 28.5 40.5Q31 38.5 31 32Z" fill="${e.yolk[0]}"/>` : '') +
  `</svg>`;

function TimeButton(props: { egg: Egg; mode: Mode; p: Palette; width: number | 'match_parent'; height: number; flex?: number; fontSize: number; withEgg?: number }) {
  const { egg, mode, p, width, height, flex, fontSize, withEgg } = props;
  const hot = mode === 'hot';
  const secs = egg[mode];
  return (
    <FlexWidget
      clickAction="OPEN_URI"
      clickActionData={{ uri: timerUri(secs, egg.name) }}
      accessibilityLabel={`${egg.name}, ${MODES[mode].toLowerCase()} su, ${fmt(secs)}`}
      style={{
        width,
        height,
        ...(flex ? { flex } : {}),
        flexDirection: 'row',
        justifyContent: 'center',
        alignItems: 'center',
        flexGap: 4,
        backgroundColor: hot ? p.accent : p.box,
        borderRadius: Math.min(14, height / 2),
      }}
    >
      {withEgg ? <SvgWidget svg={eggSvg(egg, p)} style={{ width: withEgg, height: withEgg }} /> : null}
      <TextWidget text={fmt(secs)} style={{ fontSize, fontWeight: 'bold', color: hot ? p.onAccent : p.ink }} />
    </FlexWidget>
  );
}

const Root = ({ p, pad, children }: { p: Palette; pad: number; children: React.ReactNode }) => (
  <FlexWidget
    style={{
      width: 'match_parent',
      height: 'match_parent',
      flexDirection: 'column',
      backgroundColor: p.ground,
      borderRadius: 24,
      padding: pad,
    }}
  >
    {children}
  </FlexWidget>
);

export function EggWidget({ width, height, dark }: { width: number; height: number; dark?: boolean }) {
  const p = PALETTES[dark ? 'dark' : 'light'];
  const W = Math.max(width, 100);
  const H = Math.max(height, 60);
  const pad = W < 150 || H < 150 ? 12 : 16;
  const IW = W - 2 * pad;
  const IH = H - 2 * pad;
  const gap = 6;

  // TABLO: 4 satır yumurta, 2 sütun (kaynar / soğuk). En az ~168 dp yükseklik ister.
  const headerH = 20;
  const rowH = Math.floor((IH - headerH - gap) / 4);
  if (rowH >= 30) {
    const btnH = Math.min(44, rowH - 4);
    const eggSize = Math.min(rowH - 4, W < 170 ? 24 : 32);
    const bw = W >= 260 ? 64 : W >= 190 ? 56 : Math.max(40, Math.floor((IW - eggSize - 8 - gap) / 2));
    const fs = bw >= 56 ? 15 : bw >= 46 ? 13 : 12;
    const nameRoom = IW - eggSize - 10 - 2 * bw - gap - 6;
    const nameFor = (e: Egg) => (textWidth(e.name, 14) <= nameRoom ? e.name : textWidth(e.short, 14) <= nameRoom ? e.short : null);
    const showNames = nameRoom >= textWidth('Kayısı', 14);
    const title = IW - 2 * bw - gap >= textWidth('Yumurta', 15) + 8;
    return (
      <Root p={p} pad={pad}>
        <FlexWidget style={{ width: 'match_parent', height: headerH, flexDirection: 'row', alignItems: 'center', marginBottom: gap }}>
          {title ? (
            <TextWidget text="Yumurta" style={{ fontSize: 15, fontWeight: 'bold', color: p.ink }} />
          ) : null}
          <FlexWidget style={{ flex: 1, width: 0, height: headerH }} />
          <TextWidget text={MODES.hot} style={{ width: bw, fontSize: 12, color: p.soft, textAlign: 'center' }} />
          <FlexWidget style={{ width: gap, height: headerH }} />
          <TextWidget text={MODES.cold} style={{ width: bw, fontSize: 12, color: p.soft, textAlign: 'center' }} />
        </FlexWidget>
        {EGGS.map((e) => {
          const name = showNames ? nameFor(e) : null;
          return (
            <FlexWidget key={e.id} style={{ width: 'match_parent', height: rowH, flexDirection: 'row', alignItems: 'center' }}>
              <SvgWidget svg={eggSvg(e, p)} style={{ width: eggSize, height: eggSize }} />
              <FlexWidget style={{ flex: 1, width: 0, height: rowH, flexDirection: 'row', alignItems: 'center', paddingLeft: 10 }}>
                {name ? <TextWidget text={name} style={{ fontSize: 14, fontWeight: '600', color: p.ink }} maxLines={1} truncate="END" /> : null}
              </FlexWidget>
              <TimeButton egg={e} mode="hot" p={p} width={bw} height={btnH} fontSize={fs} />
              <FlexWidget style={{ width: gap, height: btnH }} />
              <TimeButton egg={e} mode="cold" p={p} width={bw} height={btnH} fontSize={fs} />
            </FlexWidget>
          );
        })}
      </Root>
    );
  }

  // YATAY: üstte yumurtalar, altında kaynar ve soğuk satırları (4 buton yan yana).
  const labelW = IW >= 280 ? 60 : 0;
  const iconRow = 18;
  const modeRowH = Math.floor((IH - iconRow - gap * 2) / 2);
  if (modeRowH >= 28) {
    const btnH = Math.min(40, modeRowH);
    const cellW = (IW - labelW - gap * 3) / 4;
    const fs = cellW >= 52 ? 15 : cellW >= 44 ? 13 : 12;
    const modeRow = (mode: Mode) => (
      <FlexWidget style={{ width: 'match_parent', height: modeRowH, flexDirection: 'row', alignItems: 'center', flexGap: gap }}>
        {labelW ? <TextWidget text={MODES[mode]} style={{ width: labelW, fontSize: 12, color: p.soft }} /> : null}
        {EGGS.map((e) => (
          <TimeButton key={e.id} egg={e} mode={mode} p={p} width={0} flex={1} height={btnH} fontSize={fs} />
        ))}
      </FlexWidget>
    );
    return (
      <Root p={p} pad={pad}>
        <FlexWidget style={{ width: 'match_parent', height: iconRow, flexDirection: 'row', alignItems: 'center', flexGap: gap, marginBottom: gap }}>
          {labelW ? <FlexWidget style={{ width: labelW, height: iconRow }} /> : null}
          {EGGS.map((e) => (
            <FlexWidget key={e.id} style={{ flex: 1, width: 0, height: iconRow, flexDirection: 'row', justifyContent: 'center', alignItems: 'center' }}>
              <SvgWidget svg={eggSvg(e, p)} style={{ width: iconRow, height: iconRow }} />
            </FlexWidget>
          ))}
        </FlexWidget>
        {modeRow('hot')}
        <FlexWidget style={{ width: 'match_parent', height: gap }} />
        {modeRow('cold')}
      </Root>
    );
  }

  // ÇOK BASIK: tek satır, sadece kaynar su süreleri, her butonda yumurtası.
  const btnH = Math.max(28, Math.min(44, IH));
  const cellW = (IW - gap * 3) / 4;
  return (
    <Root p={p} pad={pad}>
      <FlexWidget style={{ width: 'match_parent', height: 'match_parent', flexDirection: 'row', alignItems: 'center', flexGap: gap }}>
        {EGGS.map((e) => (
          <TimeButton
            key={e.id}
            egg={e}
            mode="hot"
            p={p}
            width={0}
            flex={1}
            height={btnH}
            fontSize={cellW >= 64 ? 14 : 12}
            withEgg={cellW >= 64 ? 16 : 0}
          />
        ))}
      </FlexWidget>
    </Root>
  );
}
