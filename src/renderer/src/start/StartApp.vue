<script setup lang="ts">
document.title = '新标签页'
</script>

<template>
  <div class="start">
    <div class="mark">MOYU-MINI</div>
    <div class="hint">Type a URL to begin</div>
  </div>
</template>

<style scoped>
.start {
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  background: var(--start-bg);
  color: var(--start-mark);
}

.mark {
  font-size: 15px;
  letter-spacing: 3px;
}

.hint {
  font-size: 11px;
  color: var(--start-hint);
  letter-spacing: 1px;
}
</style>
