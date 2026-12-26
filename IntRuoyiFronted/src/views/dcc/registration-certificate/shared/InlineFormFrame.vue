<template>
  <section class="registration-inline-form">
    <header><slot name="header"></slot></header>
    <slot></slot>
    <footer><slot name="footer"></slot></footer>
  </section>
</template>
<style scoped>
.registration-inline-form { padding: 20px; background: white; }
.registration-inline-form > footer { margin-top: 20px; padding-right: 52px; }
.registration-inline-form :deep(.certificate-close) { display: none; }
</style>
