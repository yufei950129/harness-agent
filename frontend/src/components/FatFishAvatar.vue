<template>
  <svg class="fat-fish-avatar" viewBox="0 0 64 64" fill="none" aria-hidden="true">
    <defs>
      <linearGradient id="fish-body" x1="13" y1="18" x2="48" y2="49" gradientUnits="userSpaceOnUse">
        <stop stop-color="#7DD3FC" />
        <stop offset="1" stop-color="#3B82F6" />
      </linearGradient>
      <linearGradient id="fish-tail" x1="46" y1="25" x2="59" y2="42" gradientUnits="userSpaceOnUse">
        <stop stop-color="#38BDF8" />
        <stop offset="1" stop-color="#2563EB" />
      </linearGradient>
    </defs>
    <g class="fish-swim">
      <path
        d="M48.5 27.7C45.1 21 37.6 16 27.1 16 15.4 16 7 21.9 7 31.3 7 41 15.9 47.9 27.7 47.9c10.1 0 17.5-5.1 20.8-13.4v-6.8Z"
        fill="url(#fish-body)"
      />
      <path
        class="fish-tail"
        d="M48.5 27.7c4.3-5.5 8.2-7.2 12.8-5.7-1.4 4.1-3.5 7-7.1 9.1 3.5 2.3 5.7 5.2 7 9.3-4.7 1.6-8.7-.2-12.8-5.9l.1-6.8Z"
        fill="url(#fish-tail)"
      />
      <path
        class="fish-top-fin"
        d="M27.6 17.1c1-5.3 3.9-8.4 8.2-9.1-1.1 3.5-1.4 6.3-.7 8.8"
        stroke="#60A5FA"
        stroke-width="3"
        stroke-linecap="round"
        fill="none"
      />
      <path
        d="M28.4 46.9c1.8 4 5.1 6.1 9.8 6.1-1.6-2.8-2.1-5.3-1.6-7.5"
        stroke="#3B82F6"
        stroke-width="3"
        stroke-linecap="round"
        fill="none"
      />
      <circle cx="22.2" cy="27.5" r="3.3" fill="#FFFFFF" />
      <circle cx="23.2" cy="27.5" r="1.75" fill="#172033" />
      <circle cx="23.8" cy="26.8" r=".7" fill="#FFFFFF" />
      <path d="M13.9 36.2c2.3 2.4 5.2 3.7 8.6 3.9" stroke="#2563EB" stroke-width="1.8" stroke-linecap="round" opacity=".7" />
      <path
        class="fish-pectoral-fin"
        d="M34.2 39.1c2.7 3.6 6.1 5.2 10.1 4.8-1.5-2.4-2.2-4.6-2-6.7"
        fill="#60A5FA"
        opacity=".9"
      />
      <path d="M11.2 28.8c-2.6.2-4.8 1.1-6.7 2.7 2.2 1.3 4.6 1.8 7.1 1.4" fill="#7DD3FC" opacity=".8" />
    </g>
  </svg>
</template>

<style scoped>
.fat-fish-avatar {
  display: block;
  width: 100%;
  height: 100%;
  overflow: visible;
  animation: fish-float 2.2s ease-in-out infinite;
}

.fish-tail,
.fish-top-fin,
.fish-pectoral-fin {
  transform-box: fill-box;
}

.fish-tail {
  transform-origin: left center;
  animation: fish-tail-swing 0.72s ease-in-out infinite alternate;
}

.fish-top-fin {
  transform-origin: center bottom;
  animation: fish-fin-wave 1.15s ease-in-out infinite alternate;
}

.fish-pectoral-fin {
  transform-origin: left center;
  animation: fish-fin-paddle 0.9s ease-in-out infinite alternate;
}

@keyframes fish-float {
  0%,
  100% {
    transform: translateY(0) rotate(-1deg);
  }
  50% {
    transform: translateY(-1.5px) rotate(1deg);
  }
}

@keyframes fish-tail-swing {
  from {
    transform: rotate(-9deg);
  }
  to {
    transform: rotate(12deg);
  }
}

@keyframes fish-fin-wave {
  from {
    transform: rotate(-5deg);
  }
  to {
    transform: rotate(7deg);
  }
}

@keyframes fish-fin-paddle {
  from {
    transform: rotate(-8deg) translateY(0);
  }
  to {
    transform: rotate(10deg) translateY(1px);
  }
}

@media (prefers-reduced-motion: reduce) {
  .fat-fish-avatar,
  .fish-tail,
  .fish-top-fin,
  .fish-pectoral-fin {
    animation: none;
  }
}
</style>
