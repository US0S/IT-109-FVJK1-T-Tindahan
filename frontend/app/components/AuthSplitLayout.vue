<template>
  <main class="auth-page">
    <section class="auth-brand-panel" aria-label="Campus Events">
      <NuxtLink class="auth-brand" to="/" aria-label="Campus Events home">
        <span class="brand-mark">
          <img src="/campus-events-logo.jpg" alt="" />
        </span>
        <span>Campus Events</span>
      </NuxtLink>
      <div class="auth-brand-copy">
        <p class="auth-brand-eyebrow">Campus life, connected</p>
        <h2>Make room for what brings us together.</h2>
        <p>Discover gatherings, reserve your place, and stay close to your campus community.</p>
      </div>
      <div class="auth-brand-footer">
        <span>Discover</span>
        <span aria-hidden="true">·</span>
        <span>Connect</span>
        <span aria-hidden="true">·</span>
        <span>Belong</span>
      </div>
    </section>
    <section class="auth-form-column">
      <div class="auth-card">
        <slot />
      </div>
    </section>
  </main>
</template>
