import { useEffect, useMemo, useState } from 'react';
import { Mic, MicOff } from 'lucide-react';
import type { Locale, RouterMode } from '../types';

export type HudCoreState = 'idle' | 'listening' | 'thinking';

interface JarvisRadialHudProps {
  coreState: HudCoreState;
  routerMode: RouterMode;
  locale: Locale;
  onActivate: () => void;
}

const TOTAL_TICKS = 72;
const WAVE_BARS = 56;

function polarToCartesian(cx: number, cy: number, r: number, angleDeg: number) {
  const rad = ((angleDeg - 90) * Math.PI) / 180;
  return {
    x: cx + r * Math.cos(rad),
    y: cy + r * Math.sin(rad),
  };
}

function describeArc(cx: number, cy: number, r: number, startAngle: number, endAngle: number) {
  const start = polarToCartesian(cx, cy, r, endAngle);
  const end = polarToCartesian(cx, cy, r, startAngle);
  const largeArc = endAngle - startAngle <= 180 ? '0' : '1';
  return `M ${start.x.toFixed(2)} ${start.y.toFixed(2)} A ${r} ${r} 0 ${largeArc} 0 ${end.x.toFixed(2)} ${end.y.toFixed(2)}`;
}

export function JarvisRadialHud({ coreState, routerMode, locale, onActivate }: JarvisRadialHudProps) {
  const isFa = locale === 'fa';
  const [phase, setPhase] = useState(0);

  useEffect(() => {
    const prefersReduced =
      typeof window !== 'undefined' &&
      window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    if (prefersReduced) return;

    let frameId = 0;
    let last = performance.now();
    const speed = coreState === 'listening' ? 4.4 : coreState === 'thinking' ? 3.2 : 1.1;

    const tick = (now: number) => {
      const dt = Math.min(0.05, (now - last) / 1000);
      last = now;
      setPhase((p) => (p + dt * speed) % (Math.PI * 200));
      frameId = requestAnimationFrame(tick);
    };

    frameId = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frameId);
  }, [coreState]);

  const degreeTicks = useMemo(() => {
    return Array.from({ length: TOTAL_TICKS }, (_, i) => {
      const angle = (i * 360) / TOTAL_TICKS;
      const isMajor = i % 6 === 0;
      const isMid = i % 3 === 0;
      const rInner = isMajor ? 152 : isMid ? 155 : 158;
      const rOuter = 164;
      const p1 = polarToCartesian(200, 200, rInner, angle);
      const p2 = polarToCartesian(200, 200, rOuter, angle);
      return { angle, isMajor, isMid, p1, p2 };
    });
  }, []);

  const waveSpikes = useMemo(() => {
    const baseR = 140;
    const amp = coreState === 'listening' ? 22 : coreState === 'thinking' ? 14 : 7;
    return Array.from({ length: WAVE_BARS }, (_, i) => {
      const angle = (i * 360) / WAVE_BARS;
      const waveA = Math.sin(i * 0.65 + phase * 1.6);
      const waveB = Math.cos(i * 1.3 - phase * 1.1);
      const envelope = 0.45 + 0.55 * Math.abs(Math.sin(i * 0.22 + phase * 0.35));
      const len = 3 + amp * envelope * Math.abs(waveA * 0.6 + waveB * 0.4);
      const p1 = polarToCartesian(200, 200, baseR, angle);
      const p2 = polarToCartesian(200, 200, baseR + len, angle);
      return { i, p1, p2, len };
    });
  }, [coreState, phase]);

  const ariaLabel =
    coreState === 'listening'
      ? isFa
        ? 'در حال شنیدن فرمان صوتی'
        : 'Listening for voice command'
      : coreState === 'thinking'
        ? isFa
          ? 'در حال پردازش درخواست'
          : 'Processing request'
        : isFa
          ? 'شروع فرمان صوتی Jarvis (Push-to-Talk)'
          : 'Activate Jarvis Push-to-Talk voice core';

  const modeBadge =
    routerMode === 'offline' ? 'OFFLINE' : routerMode === 'online' ? 'ONLINE' : 'HYBRID';

  const primarySpinClass =
    coreState === 'listening' || coreState === 'thinking' ? 'hud-spin-fast' : 'hud-spin-slow';
  const counterSpinClass =
    coreState === 'listening' || coreState === 'thinking' ? 'hud-spin-fast-rev' : 'hud-spin-rev';

  return (
    <div className="relative flex flex-col items-center justify-center select-none">
      <div className="relative w-[290px] h-[290px] sm:w-[344px] sm:h-[344px] flex items-center justify-center">
        {/* Ambient volumetric cyan glow behind the radial core */}
        <div
          aria-hidden="true"
          className={`absolute inset-6 rounded-full transition-opacity duration-500 ${
            coreState === 'listening'
              ? 'opacity-100 hud-breathe'
              : coreState === 'thinking'
                ? 'opacity-90 hud-breathe'
                : 'opacity-70'
          }`}
          style={{
            background:
              'radial-gradient(circle, rgba(0,229,255,0.22) 0%, rgba(14,165,233,0.08) 42%, transparent 70%)',
          }}
        />

        {/* Vector Precision Radial HUD SVG */}
        <svg
          viewBox="0 0 400 400"
          className="w-full h-full overflow-visible text-sky-700 dark:text-[#00E5FF]"
          aria-hidden="true"
        >
          <defs>
            <filter id="jarvisCyanGlow" x="-30%" y="-30%" width="160%" height="160%">
              <feGaussianBlur stdDeviation="2.6" result="blur" />
              <feMerge>
                <feMergeNode in="blur" />
                <feMergeNode in="SourceGraphic" />
              </feMerge>
            </filter>
            <radialGradient id="jarvisCoreRadial" cx="50%" cy="50%" r="50%">
              <stop offset="0%" stopColor="currentColor" stopOpacity="0.28" />
              <stop offset="55%" stopColor="currentColor" stopOpacity="0.06" />
              <stop offset="100%" stopColor="currentColor" stopOpacity="0" />
            </radialGradient>
          </defs>

          {/* Outer hairline boundary arcs with corner brackets */}
          <g opacity="0.34" fill="none" stroke="currentColor" strokeWidth="1">
            <path d={describeArc(200, 200, 188, 22, 118)} />
            <path d={describeArc(200, 200, 188, 152, 240)} />
            <path d={describeArc(200, 200, 188, 268, 344)} />
            <path d={describeArc(200, 200, 176, 12, 82)} strokeWidth="2.5" opacity="0.65" />
            <path d={describeArc(200, 200, 176, 200, 262)} strokeWidth="1.5" />
          </g>

          {/* Outer calibrated degree tick ring (slow clockwise rotation) */}
          <g className={primarySpinClass}>
            {degreeTicks.map((t) => (
              <line
                key={t.angle}
                x1={t.p1.x}
                y1={t.p1.y}
                x2={t.p2.x}
                y2={t.p2.y}
                stroke="currentColor"
                strokeWidth={t.isMajor ? 1.6 : 0.85}
                opacity={t.isMajor ? 0.78 : t.isMid ? 0.45 : 0.24}
              />
            ))}
          </g>

          {/* Dynamic radial audio spectrum ring */}
          <g filter="url(#jarvisCyanGlow)">
            {waveSpikes.map((s) => (
              <line
                key={s.i}
                x1={s.p1.x}
                y1={s.p1.y}
                x2={s.p2.x}
                y2={s.p2.y}
                stroke="currentColor"
                strokeWidth={coreState === 'listening' ? 2.1 : 1.5}
                strokeLinecap="round"
                opacity={Math.min(0.95, 0.26 + s.len / 28)}
              />
            ))}
          </g>

          {/* Precision crosshair reticle lines with center cutout */}
          <g opacity="0.32" stroke="currentColor" strokeWidth="0.9">
            <line x1="200" y1="26" x2="200" y2="148" />
            <line x1="200" y1="252" x2="200" y2="374" />
            <line x1="26" y1="200" x2="148" y2="200" />
            <line x1="252" y1="200" x2="374" y2="200" />
            <line x1="88" y1="88" x2="128" y2="128" strokeDasharray="3 4" />
            <line x1="272" y1="272" x2="312" y2="312" strokeDasharray="3 4" />
            <line x1="312" y1="88" x2="272" y2="128" strokeDasharray="3 4" />
            <line x1="128" y1="272" x2="88" y2="312" strokeDasharray="3 4" />
          </g>

          {/* Counter-rotating heavy segmented arc ring */}
          <g className={counterSpinClass} filter="url(#jarvisCyanGlow)" fill="none" stroke="currentColor">
            <path d={describeArc(200, 200, 124, 10, 112)} strokeWidth="6" strokeLinecap="butt" opacity="0.88" />
            <path d={describeArc(200, 200, 124, 134, 198)} strokeWidth="3.5" opacity="0.62" />
            <path d={describeArc(200, 200, 124, 218, 304)} strokeWidth="6" opacity="0.82" />
            <path d={describeArc(200, 200, 124, 322, 352)} strokeWidth="2.5" opacity="0.52" />
          </g>

          {/* Segmented mechanical dash ring */}
          <circle
            cx="200"
            cy="200"
            r="109"
            fill="none"
            stroke="currentColor"
            strokeWidth="5"
            strokeDasharray="11 5 2 5 24 6"
            opacity="0.5"
            className={primarySpinClass}
          />

          {/* Inner high-precision rotating iris rings */}
          <g className={counterSpinClass} fill="none" stroke="currentColor">
            <path d={describeArc(200, 200, 92, 0, 74)} strokeWidth="3" opacity="0.9" />
            <path d={describeArc(200, 200, 92, 104, 178)} strokeWidth="2" opacity="0.55" />
            <path d={describeArc(200, 200, 92, 200, 286)} strokeWidth="3.5" opacity="0.86" />
            <path d={describeArc(200, 200, 92, 312, 344)} strokeWidth="1.5" opacity="0.48" />
          </g>

          <circle
            cx="200"
            cy="200"
            r="79"
            fill="url(#jarvisCoreRadial)"
            stroke="currentColor"
            strokeWidth="1.2"
            strokeDasharray="4 4"
            opacity="0.68"
            className="hud-spin-med"
          />

          <circle
            cx="200"
            cy="200"
            r="65"
            fill="none"
            stroke="currentColor"
            strokeWidth="2.2"
            opacity={coreState === 'listening' ? 0.95 : 0.65}
          />

          {/* Micro orbital technical labels (LTR fixed so angles/codes never mirror in RTL) */}
          <text
            x="200"
            y="18"
            textAnchor="middle"
            fill="currentColor"
            opacity="0.72"
            fontSize="8.5"
            fontFamily="JetBrains Mono, ui-monospace, monospace"
            letterSpacing="2"
          >
            {`CORE.SYNC [${modeBadge}]`}
          </text>
          <text
            x="382"
            y="203"
            textAnchor="middle"
            fill="currentColor"
            opacity="0.62"
            fontSize="7.5"
            fontFamily="JetBrains Mono, ui-monospace, monospace"
            letterSpacing="1.6"
            transform="rotate(90 382 203)"
          >
            NEURAL.NET
          </text>
          <text
            x="18"
            y="203"
            textAnchor="middle"
            fill="currentColor"
            opacity="0.62"
            fontSize="7.5"
            fontFamily="JetBrains Mono, ui-monospace, monospace"
            letterSpacing="1.6"
            transform="rotate(-90 18 203)"
          >
            DATA.STREAM
          </text>
        </svg>

        {/* Central Interactive Push-to-Talk Core Button */}
        <button
          type="button"
          onClick={onActivate}
          aria-label={ariaLabel}
          className={`group absolute h-24 w-24 sm:h-28 sm:w-28 rounded-full flex flex-col items-center justify-center transition-all duration-200 active:scale-95 cursor-pointer border ${
            coreState === 'listening'
              ? 'bg-sky-500/20 dark:bg-[#00E5FF]/20 border-sky-500 dark:border-[#00E5FF] text-sky-700 dark:text-[#00E5FF] shadow-[0_0_32px_rgba(0,229,255,0.45)]'
              : coreState === 'thinking'
                ? 'bg-sky-500/15 dark:bg-[#00E5FF]/14 border-sky-400 dark:border-[#00E5FF]/80 text-sky-700 dark:text-[#7DEFFF] shadow-[0_0_24px_rgba(0,229,255,0.32)]'
                : 'bg-white/90 dark:bg-[#040B16]/90 border-sky-600/40 dark:border-[#00E5FF]/45 text-sky-700 dark:text-[#00E5FF] hover:dark:border-[#00E5FF] hover:dark:shadow-[0_0_28px_rgba(0,229,255,0.35)]'
          }`}
        >
          {coreState === 'listening' ? (
            <MicOff className="h-7 w-7 sm:h-8 sm:w-8 transition-transform group-hover:scale-105" />
          ) : (
            <Mic className="h-7 w-7 sm:h-8 sm:w-8 transition-transform group-hover:scale-105" />
          )}
          <span
            dir="ltr"
            className="mt-1 font-mono text-[9px] tracking-[0.2em] uppercase opacity-80"
          >
            {coreState === 'listening'
              ? 'ACTIVE'
              : coreState === 'thinking'
                ? 'SYNC'
                : 'PTT'}
          </span>
        </button>
      </div>
    </div>
  );
}
