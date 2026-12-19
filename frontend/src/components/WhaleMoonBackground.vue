<template>
  <div class="whale-moon" aria-hidden="true">
    <svg class="whale-moon-svg" viewBox="0 0 1600 900" preserveAspectRatio="xMidYMid slice">
      <defs>
        <linearGradient id="wm-sky" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stop-color="#040a16" />
          <stop offset="42%" stop-color="#0b2036" />
          <stop offset="72%" stop-color="#28455c" />
          <stop offset="100%" stop-color="#7c4a33" />
        </linearGradient>
        <radialGradient id="wm-moon-glow" cx="50%" cy="50%" r="50%">
          <stop offset="0%" stop-color="#ffe9b0" stop-opacity="0.75" />
          <stop offset="45%" stop-color="#f4cf8b" stop-opacity="0.28" />
          <stop offset="100%" stop-color="#f4cf8b" stop-opacity="0" />
        </radialGradient>
        <radialGradient id="wm-moon" cx="42%" cy="38%" r="72%">
          <stop offset="0%" stop-color="#fffbe8" />
          <stop offset="55%" stop-color="#f6dfa4" />
          <stop offset="100%" stop-color="#d9a75f" />
        </radialGradient>
        <linearGradient id="wm-sea" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stop-color="#123246" />
          <stop offset="30%" stop-color="#0a1e2e" />
          <stop offset="100%" stop-color="#040c15" />
        </linearGradient>
        <linearGradient id="wm-whale" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0%" stop-color="#28506e" />
          <stop offset="55%" stop-color="#16324a" />
          <stop offset="100%" stop-color="#0b1c2c" />
        </linearGradient>
        <linearGradient id="wm-reflection" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stop-color="#ffd98f" stop-opacity="0.5" />
          <stop offset="100%" stop-color="#ffd98f" stop-opacity="0" />
        </linearGradient>
        <filter id="wm-blur-soft" x="-40%" y="-40%" width="180%" height="180%">
          <feGaussianBlur stdDeviation="14" />
        </filter>
        <filter id="wm-blur-tiny" x="-40%" y="-40%" width="180%" height="180%">
          <feGaussianBlur stdDeviation="4" />
        </filter>
        <clipPath id="wm-whale-body">
          <ellipse cx="0" cy="0" rx="212" ry="102" />
        </clipPath>
        <radialGradient id="wm-vignette" cx="50%" cy="42%" r="78%">
          <stop offset="0%" stop-color="#02060c" stop-opacity="0" />
          <stop offset="62%" stop-color="#02060c" stop-opacity="0" />
          <stop offset="100%" stop-color="#02060c" stop-opacity="0.6" />
        </radialGradient>
      </defs>

      <rect width="1600" height="900" fill="url(#wm-sky)" />

      <g class="wm-stars">
        <circle v-for="star in stars" :key="star.id" :cx="star.x" :cy="star.y" :r="star.r" fill="#ffffff" :style="{ animationDelay: star.delay, animationDuration: star.duration }" class="wm-star" />
      </g>

      <circle cx="1080" cy="292" r="330" fill="url(#wm-moon-glow)" class="wm-glow" />
      <g class="wm-moon-group">
        <circle cx="1080" cy="292" r="204" fill="url(#wm-moon)" />
        <g fill="#c99a55" opacity="0.4">
          <circle cx="1010" cy="230" r="26" />
          <circle cx="1120" cy="196" r="16" />
          <circle cx="1152" cy="330" r="30" />
          <circle cx="1032" cy="352" r="18" />
          <circle cx="1086" cy="268" r="10" />
        </g>
        <circle cx="1080" cy="292" r="204" fill="none" stroke="#fff3cf" stroke-opacity="0.5" stroke-width="2" />
      </g>

      <g class="wm-clouds wm-clouds-far" filter="url(#wm-blur-soft)">
        <ellipse cx="300" cy="470" rx="260" ry="46" fill="#31506a" opacity="0.75" />
        <ellipse cx="760" cy="520" rx="320" ry="52" fill="#3c5a72" opacity="0.7" />
        <ellipse cx="1320" cy="470" rx="300" ry="48" fill="#35546d" opacity="0.72" />
        <ellipse cx="520" cy="452" rx="180" ry="26" fill="#f2b27e" opacity="0.5" />
        <ellipse cx="1180" cy="440" rx="220" ry="26" fill="#f6c08b" opacity="0.55" />
      </g>
      <g class="wm-clouds wm-clouds-near" filter="url(#wm-blur-soft)">
        <ellipse cx="180" cy="600" rx="300" ry="54" fill="#20374b" opacity="0.9" />
        <ellipse cx="700" cy="640" rx="360" ry="60" fill="#264055" opacity="0.88" />
        <ellipse cx="1260" cy="610" rx="340" ry="56" fill="#223a4e" opacity="0.9" />
        <ellipse cx="420" cy="576" rx="200" ry="22" fill="#e8935a" opacity="0.55" />
        <ellipse cx="980" cy="596" rx="240" ry="24" fill="#f2a86b" opacity="0.5" />
        <ellipse cx="1440" cy="580" rx="180" ry="20" fill="#e8935a" opacity="0.45" />
      </g>

      <g class="wm-whale">
        <g transform="translate(742 430) rotate(-36)">
          <path
            d="M -176 -14 C -236 -30 -262 -74 -306 -88 C -276 -44 -272 -20 -276 0 C -272 20 -276 44 -306 88 C -262 74 -236 30 -176 14 Z"
            fill="url(#wm-whale)"
          />
          <ellipse cx="0" cy="0" rx="212" ry="102" fill="url(#wm-whale)" />
          <g clip-path="url(#wm-whale-body)">
            <ellipse cx="26" cy="62" rx="200" ry="62" fill="#cfd9e2" opacity="0.88" />
            <path d="M -150 34 q 60 26 130 24 M -140 56 q 60 24 128 22 M -128 78 q 56 20 118 18" stroke="#9fb2c0" stroke-width="3" fill="none" opacity="0.55" />
          </g>
          <ellipse cx="52" cy="66" rx="74" ry="26" fill="#12293e" transform="rotate(24 52 66)" />
          <circle cx="150" cy="-8" r="7" fill="#e8f1f8" />
          <circle cx="152" cy="-8" r="3" fill="#0b1622" />
          <path d="M 198 26 q -34 16 -72 13" stroke="#0b1622" stroke-width="4" fill="none" stroke-linecap="round" />
          <path d="M 60 -96 q 26 -18 54 -14" stroke="#3d6a8c" stroke-width="5" fill="none" stroke-linecap="round" opacity="0.8" />
        </g>
        <g class="wm-spray" fill="#dcebf6">
          <circle cx="560" cy="330" r="4" style="animation-delay: 0s" />
          <circle cx="610" cy="290" r="3" style="animation-delay: 0.7s" />
          <circle cx="520" cy="392" r="3" style="animation-delay: 1.4s" />
          <circle cx="652" cy="352" r="2.5" style="animation-delay: 2.1s" />
          <circle cx="588" cy="420" r="2" style="animation-delay: 2.8s" />
        </g>
      </g>

      <rect x="0" y="660" width="1600" height="240" fill="url(#wm-sea)" />
      <rect x="0" y="656" width="1600" height="5" fill="#e8935a" opacity="0.55" filter="url(#wm-blur-tiny)" />
      <g class="wm-reflection">
        <rect x="1006" y="664" width="148" height="220" fill="url(#wm-reflection)" filter="url(#wm-blur-tiny)" />
        <path d="M 980 700 h 200 M 1002 742 h 156 M 968 786 h 224 M 1010 828 h 140" stroke="#ffd98f" stroke-width="3" opacity="0.4" stroke-linecap="round" />
      </g>
      <g stroke="#7fa6bd" stroke-width="2" opacity="0.28" fill="none" class="wm-waves">
        <path d="M 60 726 q 60 -10 120 0 t 120 0 t 120 0" />
        <path d="M 420 792 q 70 -12 140 0 t 140 0" />
        <path d="M 1180 760 q 66 -10 132 0 t 132 0" />
      </g>

      <g class="wm-boat" transform="translate(1268 668)">
        <path d="M -74 0 C -44 20 44 20 74 0 L 54 30 C 22 40 -22 40 -54 30 Z" fill="#20100d" />
        <rect x="-26" y="-16" width="52" height="18" rx="4" fill="#33180f" />
        <g fill="#ffd27f">
          <circle cx="-14" cy="-7" r="2.4" />
          <circle cx="-2" cy="-7" r="2.4" />
          <circle cx="10" cy="-7" r="2.4" />
        </g>
        <path d="M 0 -14 L 0 -150" stroke="#20100d" stroke-width="4" />
        <path d="M -4 -146 C -46 -128 -56 -70 -44 -18 L -6 -26 C -16 -74 -14 -116 -4 -146 Z" fill="#c8352b" />
        <path d="M 6 -132 C 44 -116 52 -66 42 -18 L 10 -26 C 18 -70 16 -104 6 -132 Z" fill="#b02a22" />
        <g stroke="#7e1f18" stroke-width="2.4" fill="none" opacity="0.85">
          <path d="M -40 -108 q 18 6 34 4 M -46 -78 q 20 6 38 4 M -48 -48 q 20 6 40 4" />
          <path d="M 12 -104 q 14 4 28 2 M 12 -74 q 16 4 30 2 M 12 -46 q 16 4 30 2" />
        </g>
        <path d="M 0 -150 l 16 6 -16 6 Z" fill="#c8352b" />
      </g>

      <rect width="1600" height="900" fill="url(#wm-vignette)" />
    </svg>
  </div>
</template>

<script setup lang="ts">
interface Star {
  id: number
  x: number
  y: number
  r: number
  delay: string
  duration: string
}

function buildStars(count: number): Star[] {
  const stars: Star[] = []
  let seed = 20261214
  const random = () => {
    seed = (seed * 1664525 + 1013904223) % 4294967296
    return seed / 4294967296
  }
  for (let i = 0; i < count; i += 1) {
    stars.push({
      id: i,
      x: Math.round(random() * 1600),
      y: Math.round(random() * 560),
      r: random() > 0.86 ? 2 : 1.2,
      delay: `${(random() * 6).toFixed(2)}s`,
      duration: `${(2.6 + random() * 3.4).toFixed(2)}s`,
    })
  }
  return stars
}

const stars = buildStars(64)
</script>

<style scoped>
.whale-moon {
  position: fixed;
  inset: 0;
  overflow: hidden;
  background: #040a16;
  pointer-events: none;
}

.whale-moon-svg {
  width: 100%;
  height: 100%;
  display: block;
}

.wm-star {
  animation: wm-twinkle 3.4s ease-in-out infinite;
}

.wm-glow {
  transform-box: fill-box;
  transform-origin: center;
  animation: wm-breathe 7s ease-in-out infinite;
}

.wm-moon-group {
  transform-box: fill-box;
  transform-origin: center;
  animation: wm-moon-float 16s ease-in-out infinite;
}

.wm-clouds {
  transform-box: fill-box;
  transform-origin: center;
}

.wm-clouds-far {
  animation: wm-drift 34s ease-in-out infinite alternate;
}

.wm-clouds-near {
  animation: wm-drift 24s ease-in-out infinite alternate-reverse;
}

.wm-whale {
  transform-box: fill-box;
  transform-origin: 58% 62%;
  animation: wm-bob 8.5s ease-in-out infinite;
}

.wm-spray circle {
  animation: wm-spray 3.4s ease-out infinite;
  opacity: 0;
}

.wm-reflection {
  transform-box: fill-box;
  transform-origin: top center;
  animation: wm-shimmer 5.2s ease-in-out infinite;
}

.wm-waves {
  animation: wm-wave-slide 9s ease-in-out infinite alternate;
}

.wm-boat {
  transform-box: fill-box;
  transform-origin: 50% 90%;
  animation: wm-rock 6s ease-in-out infinite;
}

@keyframes wm-twinkle {
  0%,
  100% {
    opacity: 0.18;
  }
  50% {
    opacity: 0.95;
  }
}

@keyframes wm-breathe {
  0%,
  100% {
    opacity: 0.82;
    transform: scale(1);
  }
  50% {
    opacity: 1;
    transform: scale(1.045);
  }
}

@keyframes wm-moon-float {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-10px);
  }
}

@keyframes wm-drift {
  from {
    transform: translateX(-34px);
  }
  to {
    transform: translateX(34px);
  }
}

@keyframes wm-bob {
  0%,
  100% {
    transform: translateY(0) rotate(0deg);
  }
  50% {
    transform: translateY(-16px) rotate(1.6deg);
  }
}

@keyframes wm-spray {
  0% {
    transform: translate(0, 0);
    opacity: 0;
  }
  25% {
    opacity: 0.9;
  }
  100% {
    transform: translate(-46px, -84px);
    opacity: 0;
  }
}

@keyframes wm-shimmer {
  0%,
  100% {
    opacity: 0.55;
    transform: scaleY(1);
  }
  50% {
    opacity: 0.85;
    transform: scaleY(1.06);
  }
}

@keyframes wm-wave-slide {
  from {
    transform: translateX(-16px);
  }
  to {
    transform: translateX(16px);
  }
}

@keyframes wm-rock {
  0%,
  100% {
    transform: rotate(-2.2deg) translateY(0);
  }
  50% {
    transform: rotate(2.2deg) translateY(3px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .wm-star,
  .wm-glow,
  .wm-moon-group,
  .wm-clouds-far,
  .wm-clouds-near,
  .wm-whale,
  .wm-spray circle,
  .wm-reflection,
  .wm-waves,
  .wm-boat {
    animation: none;
  }
}
</style>
