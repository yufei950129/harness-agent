<template>
  <svg
    class="mini-companion"
    :class="[`is-${variant}`, { 'is-speaking': speaking }]"
    viewBox="0 0 140 140"
    role="img"
    :aria-label="label"
  >
    <defs>
      <linearGradient :id="gradientId" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0%" :stop-color="gradientStart" />
        <stop offset="100%" :stop-color="gradientEnd" />
      </linearGradient>
      <radialGradient :id="`${gradientId}-shine`" cx="35%" cy="24%" r="72%">
        <stop offset="0%" stop-color="#ffffff" stop-opacity="0.9" />
        <stop offset="55%" stop-color="#ffffff" stop-opacity="0.12" />
        <stop offset="100%" stop-color="#ffffff" stop-opacity="0" />
      </radialGradient>
      <clipPath :id="`${gradientId}-ocean-clip`">
        <circle cx="70" cy="68" r="52" />
      </clipPath>
      <linearGradient :id="`${gradientId}-ocean`" x1="0.12" y1="0" x2="0.72" y2="1">
        <stop offset="0%" stop-color="#9deeff" />
        <stop offset="38%" stop-color="#47c2ec" />
        <stop offset="100%" stop-color="#0d5fa7" />
      </linearGradient>
      <linearGradient :id="`${gradientId}-fish`" x1="0.15" y1="0.08" x2="0.82" y2="0.95">
        <stop offset="0%" stop-color="#ffe07a" />
        <stop offset="45%" stop-color="#ffab45" />
        <stop offset="100%" stop-color="#f36d28" />
      </linearGradient>
      <linearGradient :id="`${gradientId}-fin`" x1="0" y1="0" x2="1" y2="1">
        <stop offset="0%" stop-color="#ffd06a" />
        <stop offset="100%" stop-color="#ef7629" />
      </linearGradient>
    </defs>

    <ellipse class="mini-shadow" cx="70" cy="124" rx="34" ry="7" />

    <g v-if="variant === 'codex'" class="mini-float" stroke="#20244d" stroke-width="2.4" stroke-linejoin="round">
      <path d="M49 100v18c0 3 2 5 5 5h5v-23Z" fill="#454dcc" />
      <path d="M81 100v23h5c3 0 5-2 5-5v-18Z" fill="#454dcc" />
      <rect x="48" y="83" width="44" height="31" rx="12" fill="#555ddd" />
      <path d="M40 72c-9-13-8-28 2-39 7-8 18-9 26-3 9-11 28-11 37 1 12 15 7 34-3 43-13 14-49 14-62-2Z" :fill="gradientUrl" />
      <path d="M43 65c-3-9-1-18 5-24" fill="none" stroke="#858af4" stroke-width="3" stroke-linecap="round" />
      <rect x="43" y="38" width="55" height="34" rx="10" fill="#18234d" stroke="#15183d" />
      <path d="m52 48 8 7-8 7" fill="none" stroke="#90f4ef" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" />
      <path class="companion-smile codex-smile" d="M67 62h12" fill="none" stroke="#90f4ef" stroke-width="3" stroke-linecap="round" stroke-linejoin="round" />
      <g class="companion-mouth-open codex-mouth-open">
        <rect x="66.5" y="58.4" width="13" height="7.4" rx="3.7" fill="#90f4ef" stroke="none" />
        <rect x="69.4" y="60.2" width="7.2" height="3.8" rx="1.9" fill="#18234d" stroke="none" />
      </g>
      <path d="M44 91c-8 2-13 8-13 15 0 6 5 10 11 9l7-2" fill="#555ddd" />
      <path d="M96 91c8 2 13 8 13 15 0 6-5 10-11 9l-7-2" fill="#555ddd" />
      <circle cx="67" cy="96" r="2" fill="#8ef4ef" stroke="none" />
      <circle cx="76" cy="96" r="2" fill="#8ef4ef" stroke="none" />
    </g>

    <g v-else-if="variant === 'dewey'" class="mini-float" stroke="#285b8f" stroke-width="2.4" stroke-linejoin="round">
      <path d="M51 100v18c0 4 3 7 7 7h5v-25ZM89 100v25h5c4 0 7-3 7-7v-18Z" fill="#8fd8ff" />
      <path d="M70 13c14 24 35 45 35 69 0 23-15 38-35 38s-35-15-35-38c0-24 21-45 35-69Z" :fill="gradientUrl" />
      <path d="M70 13c14 24 35 45 35 69" fill="none" stroke="#e4f7ff" stroke-width="3" stroke-linecap="round" opacity="0.85" />
      <ellipse cx="57" cy="76" rx="6" ry="8" fill="#17213d" stroke="none" />
      <ellipse cx="84" cy="76" rx="6" ry="8" fill="#17213d" stroke="none" />
      <circle cx="59" cy="73" r="2" fill="#fff" stroke="none" />
      <circle cx="86" cy="73" r="2" fill="#fff" stroke="none" />
      <path class="companion-smile dewey-smile" d="M65 91c4 4 8 4 12 0" fill="none" stroke="#1c2948" stroke-width="2.4" stroke-linecap="round" />
      <g class="companion-mouth-open dewey-mouth-open">
        <ellipse cx="71" cy="92.5" rx="4.7" ry="4.1" fill="#17213d" stroke="none" />
        <ellipse cx="71" cy="94.1" rx="2.3" ry="1.2" fill="#ff9fbe" stroke="none" />
      </g>
      <circle cx="48" cy="94" r="4" fill="#ff9fbe" stroke="none" opacity="0.8" />
      <circle cx="94" cy="94" r="4" fill="#ff9fbe" stroke="none" opacity="0.8" />
    </g>

    <g v-else-if="variant === 'fireball'" class="mini-float" stroke="#9e3e14" stroke-width="2.4" stroke-linejoin="round">
      <path d="M52 101v20c0 3 2 5 5 5h5v-25ZM83 101v25h5c3 0 5-2 5-5v-20Z" fill="#e86f29" />
      <path d="M70 9c3 17 15 20 13 35 8-2 12-11 13-18 10 15 9 27 3 38-6 12-17 19-29 19-17 0-30-12-30-29 0-14 9-27 19-37-1 13 4 18 11 23 6-14-5-20 0-31Z" :fill="gradientUrl" />
      <path d="M52 70c0-12 7-20 14-25-1 10 4 15 9 18 3-9-2-15 1-23 10 10 14 21 13 31-1 12-10 20-22 20-9 0-15-8-15-21Z" fill="#ffb62d" stroke="none" opacity="0.95" />
      <ellipse cx="61" cy="82" rx="4.5" ry="5.5" fill="#342010" stroke="none" />
      <ellipse cx="81" cy="82" rx="4.5" ry="5.5" fill="#342010" stroke="none" />
      <path class="companion-smile fireball-smile" d="M66 92c3 2 6 2 9 0" fill="none" stroke="#532d16" stroke-width="2.3" stroke-linecap="round" />
      <g class="companion-mouth-open fireball-mouth-open">
        <ellipse cx="70" cy="93.2" rx="4.4" ry="3.8" fill="#532d16" stroke="none" />
        <ellipse cx="70" cy="94.6" rx="2.1" ry="1.1" fill="#ff9a3c" stroke="none" />
      </g>
      <circle cx="70" cy="103" r="9" fill="#fff5dd" stroke="#9e3e14" />
      <path d="M67 108c-3-4-2-8 3-11 0 4 4 5 3 9 2-1 3-2 4-4 2 5-2 8-5 9Z" fill="#ff7a1a" stroke="none" />
    </g>

    <g v-else-if="variant === 'hoots'" class="mini-float" stroke="#6e3a17" stroke-width="2.4" stroke-linejoin="round">
      <ellipse cx="70" cy="125" rx="31" ry="6" fill="#e6d8c7" stroke="none" />
      <path d="M38 68C35 41 49 20 70 20s35 21 32 48c-2 27-14 46-32 46S40 95 38 68Z" :fill="gradientUrl" />
      <path d="M46 36c3-12 11-20 21-17l-5 21ZM94 36c-3-12-11-20-21-17l5 21Z" fill="#c46e2b" />
      <path d="M44 45c-15 8-17 34-5 47 9 10 17 2 9-10-5-8-5-23-4-37ZM96 45c15 8 17 34 5 47-9 10-17 2-9-10 5-8 5-23 4-37Z" fill="#d98032" />
      <ellipse cx="56" cy="69" rx="16" ry="18" fill="#fff8e9" />
      <ellipse cx="84" cy="69" rx="16" ry="18" fill="#fff8e9" />
      <circle cx="57" cy="71" r="7" fill="#2b2017" stroke="none" />
      <circle cx="84" cy="71" r="7" fill="#2b2017" stroke="none" />
      <circle cx="60" cy="68" r="2.2" fill="#fff" stroke="none" />
      <circle cx="87" cy="68" r="2.2" fill="#fff" stroke="none" />
      <circle cx="56" cy="69" r="22" fill="none" stroke="#352117" stroke-width="3" />
      <circle cx="84" cy="69" r="22" fill="none" stroke="#352117" stroke-width="3" />
      <path class="hoots-beak" d="M70 74l-6 9h12Z" fill="#f1a21d" />
      <g class="companion-mouth-open hoots-mouth-open">
        <ellipse cx="70" cy="85" rx="3.6" ry="3.3" fill="#5a2c12" stroke="none" />
        <ellipse cx="70" cy="86.3" rx="1.7" ry="1" fill="#f28d63" stroke="none" />
      </g>
      <path class="companion-smile hoots-smile" d="M58 93c7 6 17 6 24 0" fill="none" stroke="#6e3a17" stroke-width="2.3" stroke-linecap="round" />
    </g>

    <g v-else-if="variant === 'fatfish'" class="fatfish-scene">
      <circle cx="70" cy="68" r="52" :fill="oceanUrl" stroke="#184b78" stroke-width="2.6" />
      <g :clip-path="oceanClipUrl">
        <path class="fatfish-rays" d="M30 18 L70 18 L50 93 L16 64Z" fill="#e8fcff" opacity="0.16" />
        <path class="fatfish-rays fatfish-rays-2" d="M55 16 L83 16 L94 82 L61 74Z" fill="#e8fcff" opacity="0.1" />
        <path class="fatfish-wave" d="M12 37 Q29 29 46 37 T80 37 T114 35 T132 36 V12 H12Z" fill="#d5fbff" opacity="0.26" />
        <path class="fatfish-wave fatfish-wave-2" d="M10 43 Q27 36 44 43 T78 43 T112 42 T132 43" fill="none" stroke="#dffcff" stroke-width="1.6" stroke-linecap="round" opacity="0.32" />

        <path d="M14 109 Q32 101 50 108 T86 108 T126 106 V124 H14Z" fill="#0a4d88" opacity="0.75" />
        <path d="M18 116 Q38 109 58 115 T98 114 T124 115" fill="none" stroke="#54b8d7" stroke-width="2" stroke-linecap="round" opacity="0.5" />
        <path class="fatfish-weed" d="M31 121 C23 111 37 105 29 94" fill="none" stroke="#32c5a8" stroke-width="3.2" stroke-linecap="round" />
        <path d="M31 113 C39 108 41 103 41 97" fill="none" stroke="#4bd8b6" stroke-width="2.2" stroke-linecap="round" />
        <path class="fatfish-coral" d="M108 121 C107 111 112 105 106 98 M110 112 C116 109 118 103 120 98" fill="none" stroke="#ff9aaf" stroke-width="2.8" stroke-linecap="round" />

        <path class="fatfish-trail" d="M24 63 C20 64 18 66 16 70 M25 88 C21 89 18 90 16 92" fill="none" stroke="#e9fdff" stroke-width="1.8" stroke-linecap="round" opacity="0.42" />

        <g class="fatfish-swim">
          <path class="fatfish-tail" d="M48 75 C41 75 34 69 24 61 C25 69 28 74 33 77 C28 81 25 86 23 94 C34 87 41 82 48 80Z" :fill="finUrl" stroke="#7a3814" stroke-width="2.4" stroke-linejoin="round" />
          <path class="fatfish-dorsal" d="M58 53 C63 39 76 39 84 54 C75 50 66 50 58 53Z" :fill="finUrl" stroke="#7a3814" stroke-width="2.2" stroke-linejoin="round" />
          <path d="M59 95 C63 103 74 105 81 96 C74 98 66 98 59 95Z" :fill="finUrl" stroke="#7a3814" stroke-width="2" stroke-linejoin="round" />
          <path d="M43 75 C43 58 54 47 72 47 C90 47 103 57 104 74 C105 90 92 99 73 99 C55 99 43 91 43 75Z" :fill="fishUrl" stroke="#73350f" stroke-width="2.6" />
          <path d="M55 90 C65 99 88 98 98 84 C91 92 67 95 55 90Z" fill="#ffefb8" opacity="0.62" />
          <path d="M62 57 C68 54 78 54 85 57" fill="none" stroke="#fff2b8" stroke-width="2.4" stroke-linecap="round" opacity="0.65" />
          <path d="M60 68 q4 4 8 0 M67 62 q4 4 8 0 M71 71 q4 4 8 0" fill="none" stroke="#d95e1f" stroke-width="1.5" stroke-linecap="round" opacity="0.5" />
          <path class="fatfish-fin" d="M78 80 C73 81 68 85 65 91 C72 90 78 87 82 82Z" :fill="finUrl" stroke="#8a4318" stroke-width="1.6" stroke-linejoin="round" />
          <circle cx="86" cy="65" r="7.2" fill="#ffffff" stroke="#73350f" stroke-width="1.8" />
          <g class="fatfish-pupil">
            <circle cx="88" cy="66" r="3.6" fill="#1a2842" />
            <circle cx="89.5" cy="64.7" r="1.25" fill="#ffffff" />
          </g>
          <circle cx="86" cy="81" r="4" fill="#ff768f" opacity="0.42" />
          <path d="M99 80 C102 82 104 80 104 78" fill="none" stroke="#73350f" stroke-width="2.1" stroke-linecap="round" />
          <path d="M104 76 C107 75 109 77 108 79 C107 81 105 80 103 79Z" fill="#ff8b7b" stroke="#73350f" stroke-width="1.4" stroke-linejoin="round" />
        </g>

        <g class="fatfish-front">
          <path class="fatfish-front-tail" d="M62 95 C56 103 57 110 70 109 C83 110 84 103 78 95Z" :fill="finUrl" stroke="#7a3814" stroke-width="2.2" stroke-linejoin="round" />
          <path class="fatfish-front-fin left" d="M47 75 C39 75 32 81 33 91 C39 89 45 86 50 82Z" :fill="finUrl" stroke="#7a3814" stroke-width="2.2" stroke-linejoin="round" />
          <path class="fatfish-front-fin right" d="M93 75 C101 75 108 81 107 91 C101 89 95 86 90 82Z" :fill="finUrl" stroke="#7a3814" stroke-width="2.2" stroke-linejoin="round" />
          <path class="fatfish-front-dorsal" d="M59 54 C63 41 77 41 81 54 C75 51 65 51 59 54Z" :fill="finUrl" stroke="#7a3814" stroke-width="2.2" stroke-linejoin="round" />
          <path d="M44 76 C44 61 55 51 70 51 C85 51 96 61 96 76 C97 90 86 99 70 99 C54 99 43 90 44 76Z" :fill="fishUrl" stroke="#73350f" stroke-width="2.6" />
          <path d="M52 89 C59 98 81 98 89 89 C84 95 60 96 52 89Z" fill="#ffefb8" opacity="0.62" />
          <path d="M60 59 C65 56 75 56 80 59" fill="none" stroke="#fff2b8" stroke-width="2.2" stroke-linecap="round" opacity="0.65" />
          <path d="M61 66 q3.2 3 6.4 0 M72.5 66 q3.2 3 6.4 0" fill="none" stroke="#d95e1f" stroke-width="1.5" stroke-linecap="round" opacity="0.5" />
          <g class="fatfish-front-eye">
            <ellipse cx="57" cy="71" rx="8" ry="8.2" fill="#ffffff" stroke="#73350f" stroke-width="1.8" />
            <circle cx="57" cy="71.5" r="3.8" fill="#1a2842" />
            <circle cx="58.2" cy="70.2" r="1.25" fill="#ffffff" />
          </g>
          <g class="fatfish-front-eye">
            <ellipse cx="83" cy="71" rx="8" ry="8.2" fill="#ffffff" stroke="#73350f" stroke-width="1.8" />
            <circle cx="83" cy="71.5" r="3.8" fill="#1a2842" />
            <circle cx="84.2" cy="70.2" r="1.25" fill="#ffffff" />
          </g>
          <circle cx="48" cy="84" r="4" fill="#ff768f" opacity="0.42" />
          <circle cx="92" cy="84" r="4" fill="#ff768f" opacity="0.42" />
          <g class="fatfish-front-mouth">
            <ellipse cx="70" cy="86" rx="5.2" ry="4.4" fill="#7a2e12" stroke="#73350f" stroke-width="1.5" />
            <ellipse cx="70" cy="88" rx="2.8" ry="1.5" fill="#ff8b9a" />
          </g>
          <g class="fatfish-front-waves" fill="none" stroke="#fff1a8" stroke-width="1.9" stroke-linecap="round">
            <path class="fatfish-front-wave" d="M43 64 Q38 72 43 80" />
            <path class="fatfish-front-wave delay" d="M37 59 Q29 72 37 85" />
            <path class="fatfish-front-wave" d="M97 64 Q102 72 97 80" />
            <path class="fatfish-front-wave delay" d="M103 59 Q111 72 103 85" />
          </g>
        </g>

        <circle class="fatfish-bubble b1" cx="103" cy="38" r="3" fill="#ffffff" fill-opacity="0.35" stroke="#ecfdff" stroke-width="1" />
        <circle class="fatfish-bubble b2" cx="112" cy="51" r="1.8" fill="#ffffff" fill-opacity="0.35" stroke="#ecfdff" stroke-width="0.9" />
        <circle class="fatfish-bubble b3" cx="96" cy="29" r="1.6" fill="#ffffff" fill-opacity="0.35" stroke="#ecfdff" stroke-width="0.8" />
        <circle class="fatfish-bubble b4" cx="112" cy="72" r="2.4" fill="#ffffff" fill-opacity="0.38" stroke="#ecfdff" stroke-width="1" />
      </g>
      <path d="M31 40 A46 46 0 0 1 73 22" fill="none" stroke="#ffffff" stroke-width="3" stroke-linecap="round" opacity="0.3" />
      <circle cx="70" cy="68" r="52" fill="none" stroke="#ffffff" stroke-opacity="0.5" stroke-width="1" />
    </g>

    <g v-else class="mini-float" stroke="#4a4037" stroke-width="2.4" stroke-linejoin="round">
      <path d="M51 103v17c0 4 3 6 7 6h5v-23ZM84 103v23h5c4 0 7-2 7-6v-17Z" fill="#9b8e7f" />
      <path d="M44 100c-15-2-25-12-25-27 0-12 6-24 17-32 3-12 16-20 29-16 8-7 21-5 27 4 13 2 20 12 20 23 13 8 15 24 8 35-7 12-24 18-40 18-14 0-25-2-36-5Z" :fill="gradientUrl" />
      <path d="M40 45c9-10 26-10 36-2 9-10 24-10 32 0" fill="none" stroke="#c8baaa" stroke-width="4" stroke-linecap="round" />
      <path d="M56 58c-7 1-11 6-10 11 1 5 6 8 12 7M84 58c7 1 11 6 10 11-1 5-6 8-12 7" fill="#a99b8b" />
      <rect x="55" y="70" width="8" height="6" rx="3" fill="#29231f" stroke="none" />
      <rect x="77" y="70" width="8" height="6" rx="3" fill="#29231f" stroke="none" />
      <path class="companion-smile rocky-smile" d="M66 88c3 2 5 2 8 0" fill="none" stroke="#4a4037" stroke-width="2.2" stroke-linecap="round" />
      <g class="companion-mouth-open rocky-mouth-open">
        <ellipse cx="70" cy="89.2" rx="4.1" ry="3.6" fill="#4a4037" stroke="none" />
        <ellipse cx="70" cy="90.5" rx="1.9" ry="1.05" fill="#d8cbb9" stroke="none" />
      </g>
      <path d="M34 37l-5-14 16 7ZM106 35l8-12 2 18Z" fill="#c1b29f" />
    </g>

    <g
      v-if="speaking && variant !== 'fatfish'"
      class="companion-reading-waves"
      fill="none"
      stroke-width="2.2"
      stroke-linecap="round"
    >
      <path class="companion-reading-wave wave-1" d="M104 58 Q109 68 104 78" />
      <path class="companion-reading-wave wave-2" d="M111 52 Q118 68 111 84" />
      <path class="companion-reading-wave wave-3" d="M118 46 Q126 68 118 90" />
    </g>

    <path
      class="mini-shine"
      d="M45 34c8-10 21-15 33-12"
      fill="none"
      stroke="#ffffff"
      stroke-width="4"
      stroke-linecap="round"
      opacity="0.32"
    />
    <circle class="mini-spark" cx="108" cy="28" r="2.5" />
  </svg>
</template>

<script setup lang="ts">
import { computed } from 'vue'

type CompanionVariant = 'codex' | 'dewey' | 'fatfish' | 'fireball' | 'hoots' | 'rocky'

const props = withDefaults(
  defineProps<{
    variant?: CompanionVariant
    label?: string
    speaking?: boolean
  }>(),
  {
    variant: 'codex',
    label: '智能伙伴',
    speaking: false,
  },
)

const gradientId = computed(() => `mini-gradient-${props.variant}-${Math.random().toString(36).slice(2)}`)
const gradientUrl = computed(() => `url(#${gradientId.value})`)
const oceanUrl = computed(() => `url(#${gradientId.value}-ocean)`)
const fishUrl = computed(() => `url(#${gradientId.value}-fish)`)
const finUrl = computed(() => `url(#${gradientId.value}-fin)`)
const oceanClipUrl = computed(() => `url(#${gradientId.value}-ocean-clip)`)

const gradientStart = computed(() => {
  const colors: Record<CompanionVariant, string> = {
    codex: '#8d92ff',
    dewey: '#8ee8ff',
    fatfish: '#ffe07a',
    fireball: '#ffd04d',
    hoots: '#f4ad4f',
    rocky: '#d8cbb9',
  }
  return colors[props.variant]
})

const gradientEnd = computed(() => {
  const colors: Record<CompanionVariant, string> = {
    codex: '#4e55d8',
    dewey: '#47aee8',
    fatfish: '#f36d28',
    fireball: '#ed651f',
    hoots: '#b65d21',
    rocky: '#8e8172',
  }
  return colors[props.variant]
})
</script>

<style scoped>
.mini-companion {
  display: block;
  width: 100%;
  height: 100%;
  overflow: visible;
}

.mini-shadow {
  fill: rgba(45, 50, 62, 0.12);
}

.is-fatfish .mini-shadow {
  fill: rgba(10, 65, 110, 0.15);
}

.is-fatfish .mini-shine,
.is-fatfish .mini-spark {
  display: none;
}

.mini-float {
  transform-origin: 70px 80px;
  animation: companion-float 3.4s ease-in-out infinite;
}

.mini-companion.is-speaking .mini-float {
  animation: companion-reading-bob 0.95s ease-in-out infinite;
}

.companion-reading-waves {
  stroke: var(--brand, #4f8cff);
}

.is-codex .companion-reading-waves {
  stroke: #858af4;
}

.is-dewey .companion-reading-waves {
  stroke: #38a8e8;
}

.is-fireball .companion-reading-waves {
  stroke: #f28a2b;
}

.is-hoots .companion-reading-waves {
  stroke: #e8a23a;
}

.is-rocky .companion-reading-waves {
  stroke: #9b8e7f;
}

.companion-reading-wave {
  opacity: 0;
  transform-box: fill-box;
  transform-origin: left center;
}

.mini-companion.is-speaking .companion-reading-wave {
  animation: companion-reading-wave 1.05s ease-out infinite;
}

.mini-companion.is-speaking .companion-reading-wave.wave-2 {
  animation-delay: 0.18s;
}

.mini-companion.is-speaking .companion-reading-wave.wave-3 {
  animation-delay: 0.36s;
}

.companion-smile,
.companion-mouth-open {
  transition: opacity 0.12s ease;
}

.companion-mouth-open {
  opacity: 0;
  transform-box: fill-box;
  transform-origin: center;
}

.mini-companion.is-speaking .companion-smile {
  opacity: 0;
}

.mini-companion.is-speaking .companion-mouth-open {
  opacity: 1;
  animation: companion-talk-mouth 0.34s ease-in-out infinite alternate;
}

.hoots-beak {
  transform-box: fill-box;
  transform-origin: center top;
}

.mini-companion.is-speaking .hoots-beak {
  animation: hoots-beak-talk 0.34s ease-in-out infinite alternate;
}

.mini-spark {
  fill: var(--brand-light);
  opacity: 0.7;
  animation: companion-spark 2.8s ease-in-out infinite;
}

.is-fireball .mini-spark,
.is-hoots .mini-spark {
  fill: #f5a623;
}

.fatfish-swim {
  transform-box: fill-box;
  transform-origin: center;
  animation: fatfish-swim 3.6s ease-in-out infinite;
}

.fatfish-tail {
  transform-box: fill-box;
  transform-origin: right center;
  animation: fatfish-tail 0.72s ease-in-out infinite alternate;
}

.fatfish-fin {
  transform-box: fill-box;
  transform-origin: left center;
  animation: fatfish-fin 0.9s ease-in-out infinite alternate;
}

.fatfish-dorsal {
  transform-box: fill-box;
  transform-origin: center bottom;
  animation: fatfish-dorsal 1.3s ease-in-out infinite alternate;
}

.fatfish-rays {
  transform-box: fill-box;
  transform-origin: center top;
  animation: fatfish-rays 5.6s ease-in-out infinite;
}

.fatfish-rays-2 {
  animation-delay: -2.1s;
}

.fatfish-wave {
  animation: fatfish-wave 4.8s ease-in-out infinite alternate;
}

.fatfish-wave-2 {
  animation-duration: 4.1s;
  animation-direction: alternate-reverse;
}

.fatfish-weed {
  transform-box: fill-box;
  transform-origin: center bottom;
  animation: fatfish-weed 3.1s ease-in-out infinite alternate;
}

.fatfish-coral {
  transform-box: fill-box;
  transform-origin: center bottom;
  animation: fatfish-weed 3.7s ease-in-out infinite alternate-reverse;
}

.fatfish-bubble {
  transform-box: fill-box;
  transform-origin: center;
  animation: fatfish-bubble 3.4s ease-in-out infinite;
}

.fatfish-bubble.b2 {
  animation-duration: 4.1s;
  animation-delay: -1.3s;
}

.fatfish-bubble.b3 {
  animation-duration: 3s;
  animation-delay: -2.1s;
}

.fatfish-bubble.b4 {
  animation-duration: 3.8s;
  animation-delay: -0.7s;
}

.fatfish-trail {
  animation: fatfish-trail 1.8s ease-in-out infinite alternate;
}

.fatfish-swim,
.fatfish-front {
  transition: opacity 160ms ease;
}

.fatfish-front {
  opacity: 0;
  transform-box: fill-box;
  transform-origin: center;
}

.fatfish-front-tail,
.fatfish-front-fin,
.fatfish-front-dorsal,
.fatfish-front-mouth,
.fatfish-front-wave {
  transform-box: fill-box;
}

.fatfish-front-tail {
  transform-origin: center top;
}

.fatfish-front-fin.left {
  transform-origin: right center;
}

.fatfish-front-fin.right {
  transform-origin: left center;
}

.fatfish-front-dorsal {
  transform-origin: center bottom;
}

.fatfish-front-mouth,
.fatfish-front-wave {
  transform-origin: center;
}

.fatfish-front-wave {
  opacity: 0;
}

.mini-companion.is-speaking .fatfish-swim {
  opacity: 0;
  animation: none;
}

.mini-companion.is-speaking .fatfish-front {
  opacity: 1;
  animation: fatfish-front-bob 0.95s ease-in-out infinite;
}

.mini-companion.is-speaking .fatfish-front-tail {
  animation: fatfish-front-tail 1.05s ease-in-out infinite alternate;
}

.mini-companion.is-speaking .fatfish-front-fin.left {
  animation: fatfish-front-fin-left 1.05s ease-in-out infinite alternate;
}

.mini-companion.is-speaking .fatfish-front-fin.right {
  animation: fatfish-front-fin-right 1.05s ease-in-out infinite alternate;
}

.mini-companion.is-speaking .fatfish-front-dorsal {
  animation: fatfish-dorsal 1.05s ease-in-out infinite alternate;
}

.mini-companion.is-speaking .fatfish-front-mouth {
  animation: companion-talk-mouth 0.32s ease-in-out infinite alternate;
}

.mini-companion.is-speaking .fatfish-front-wave {
  animation: fatfish-front-wave 1.05s ease-out infinite;
}

.mini-companion.is-speaking .fatfish-front-wave.delay {
  animation-delay: 0.22s;
}

@keyframes companion-float {
  0%,
  100% {
    transform: translateY(0) rotate(0);
  }
  50% {
    transform: translateY(-3px) rotate(-1deg);
  }
}

@keyframes companion-spark {
  0%,
  100% {
    opacity: 0.25;
    transform: scale(0.75);
  }
  50% {
    opacity: 0.9;
    transform: scale(1.15);
  }
}

@keyframes companion-reading-bob {
  0%,
  100% {
    transform: translateY(0) rotate(-1.2deg);
  }
  40% {
    transform: translateY(-2.5px) rotate(1.4deg);
  }
  70% {
    transform: translateY(-1px) rotate(0.5deg);
  }
}

@keyframes companion-reading-wave {
  0% {
    opacity: 0;
    transform: translateX(-1px) scale(0.85);
  }
  40% {
    opacity: 0.9;
  }
  100% {
    opacity: 0;
    transform: translateX(3px) scale(1.05);
  }
}

@keyframes companion-talk-mouth {
  from {
    transform: scaleY(0.28) scaleX(0.9);
  }
  to {
    transform: scaleY(1.12) scaleX(1.03);
  }
}

@keyframes hoots-beak-talk {
  from {
    transform: scaleY(0.86) rotate(-1.5deg);
  }
  to {
    transform: scaleY(1.08) rotate(1.5deg);
  }
}

@keyframes fatfish-front-bob {
  0%,
  100% {
    transform: translateY(0) rotate(-1.4deg);
  }
  40% {
    transform: translateY(-2.8px) rotate(1.2deg);
  }
  70% {
    transform: translateY(-1px) rotate(0.4deg);
  }
}

@keyframes fatfish-front-tail {
  from {
    transform: rotate(-6deg) scaleY(0.95);
  }
  to {
    transform: rotate(7deg) scaleY(1.04);
  }
}

@keyframes fatfish-front-fin-left {
  from {
    transform: rotate(-5deg);
  }
  to {
    transform: rotate(8deg);
  }
}

@keyframes fatfish-front-fin-right {
  from {
    transform: rotate(5deg);
  }
  to {
    transform: rotate(-8deg);
  }
}

@keyframes fatfish-front-wave {
  0% {
    opacity: 0;
    transform: scale(0.75);
  }
  35% {
    opacity: 0.95;
    transform: scale(1);
  }
  100% {
    opacity: 0;
    transform: scale(1.18);
  }
}

@keyframes fatfish-swim {
  0%,
  100% {
    transform: translate(0, 0) rotate(-1.5deg);
  }
  50% {
    transform: translate(3px, -2px) rotate(1.5deg);
  }
}

@keyframes fatfish-tail {
  from {
    transform: rotate(-10deg);
  }
  to {
    transform: rotate(11deg);
  }
}

@keyframes fatfish-fin {
  from {
    transform: rotate(-8deg);
  }
  to {
    transform: rotate(10deg);
  }
}

@keyframes fatfish-dorsal {
  from {
    transform: rotate(-4deg);
  }
  to {
    transform: rotate(5deg);
  }
}

@keyframes fatfish-rays {
  0%,
  100% {
    opacity: 0.55;
    transform: translateX(-2px) skewX(-3deg);
  }
  50% {
    opacity: 1;
    transform: translateX(3px) skewX(2deg);
  }
}

@keyframes fatfish-wave {
  from {
    transform: translateX(-3px);
  }
  to {
    transform: translateX(3px);
  }
}

@keyframes fatfish-weed {
  from {
    transform: rotate(-4deg);
  }
  to {
    transform: rotate(5deg);
  }
}

@keyframes fatfish-bubble {
  0% {
    opacity: 0;
    transform: translate(0, 6px) scale(0.7);
  }
  22% {
    opacity: 0.85;
  }
  72% {
    opacity: 0.65;
  }
  100% {
    opacity: 0;
    transform: translate(4px, -10px) scale(1.05);
  }
}

@keyframes fatfish-trail {
  from {
    opacity: 0.25;
    transform: translateX(1px);
  }
  to {
    opacity: 0.6;
    transform: translateX(-2px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .mini-float,
  .mini-spark,
  .fatfish-swim,
  .fatfish-tail,
  .fatfish-fin,
  .fatfish-dorsal,
  .fatfish-rays,
  .fatfish-wave,
  .fatfish-weed,
  .fatfish-coral,
  .fatfish-bubble,
  .fatfish-trail,
  .fatfish-front,
  .fatfish-front-tail,
  .fatfish-front-fin,
  .fatfish-front-dorsal,
  .fatfish-front-mouth,
  .fatfish-front-wave,
  .companion-mouth-open,
  .hoots-beak {
    animation: none;
  }

  .mini-companion.is-speaking .mini-float,
  .mini-companion.is-speaking .fatfish-front,
  .mini-companion.is-speaking .fatfish-front-tail,
  .mini-companion.is-speaking .fatfish-front-fin,
  .mini-companion.is-speaking .fatfish-front-dorsal,
  .mini-companion.is-speaking .fatfish-front-mouth,
  .mini-companion.is-speaking .fatfish-front-wave,
  .mini-companion.is-speaking .companion-mouth-open,
  .mini-companion.is-speaking .hoots-beak,
  .mini-companion.is-speaking .companion-reading-wave {
    animation: none;
  }
}
</style>
