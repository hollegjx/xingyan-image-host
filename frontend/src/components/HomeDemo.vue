<script setup lang="ts">
/**
 * 首页演示窗：12 秒循环的纯 CSS 动画，演示「拖入上传 → 自动识别 → 按颜色找图 → 复制直链」。
 * 只用于展示，不可交互，读屏跳过。做法见 mono-apple-ui skill 的 references/hero-demo.md。
 * 减少动态效果（系统设置或站内偏好）时直接显示最终状态。
 */
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { usePreferencesStore } from '@/stores/usePreferencesStore'

const preferences = usePreferencesStore()
const systemReduced = ref(false)
let query: MediaQueryList | undefined
function syncQuery() {
  systemReduced.value = !!query?.matches
}
onMounted(() => {
  query = window.matchMedia?.('(prefers-reduced-motion: reduce)')
  syncQuery()
  query?.addEventListener?.('change', syncQuery)
})
onBeforeUnmount(() => query?.removeEventListener?.('change', syncQuery))
const still = computed(() => systemReduced.value || preferences.reduceMotion)
const tiles = [1, 2, 3, 4, 5]
</script>

<template>
  <div class="xt-stage" :class="{ 'is-still': still }" aria-hidden="true">
    <div class="xt-window">
      <div class="xt-chrome">
        <i /><i /><i />
        <span>我的灵感库 · 星檐图床</span>
      </div>

      <aside class="xt-side">
        <div class="xt-brand"><b /><span>星檐</span></div>
        <p class="xt-label">发现</p>
        <div class="xt-nav">图库</div>
        <p class="xt-label">工作台</p>
        <div class="xt-nav">投稿</div>
        <div class="xt-nav is-active">空间</div>
        <div class="xt-nav">团队</div>
        <div class="xt-usage">
          <p>空间用量</p>
          <div class="xt-bar"><i /></div>
        </div>
      </aside>

      <section class="xt-main">
        <div class="xt-head">
          <strong>我的灵感库</strong>
          <span class="xt-count"
            ><em class="xt-count-a">12 张</em><em class="xt-count-b">13 张</em></span
          >
        </div>
        <div class="xt-tools">
          <span class="xt-search">搜索空间内图片</span>
          <span class="xt-chip"><i />主色调相近 · 3 张</span>
          <span class="xt-upload">＋ 上传</span>
        </div>
        <div class="xt-grid">
          <div class="xt-slot">
            <div class="xt-drop">拖到这里上传</div>
            <div class="xt-art a0 xt-new" />
            <div class="xt-progress"><i /></div>
            <b class="xt-check">✓</b>
            <div class="xt-ghost"><div class="xt-art a0" /></div>
            <svg class="xt-cursor xt-cursor-a" viewBox="0 0 18 18">
              <path
                d="M3 1.5v13l3.6-3.3 2.5 5.3 2.3-1.1-2.5-5.2h4.9L3 1.5Z"
                fill="#1d1d1f"
                stroke="#fff"
                stroke-width="1.2"
                stroke-linejoin="round"
              />
            </svg>
          </div>
          <div v-for="tile in tiles" :key="tile" :class="`xt-tile xt-t${tile}`">
            <div :class="`xt-art a${tile}`" />
          </div>
        </div>
        <div class="xt-toast">直链已复制</div>
      </section>

      <aside class="xt-panel">
        <p class="xt-hint">选一张图片，查看信息</p>
        <div class="xt-info">
          <div class="xt-thumb"><div class="xt-art a0" /></div>
          <div class="xt-name">晨雾山谷.jpg</div>
          <div class="xt-row r1"><span>尺寸</span><b>1600 × 1063</b></div>
          <div class="xt-row r2"><span>格式</span><b>JPEG</b></div>
          <div class="xt-row r3"><span>大小</span><b>154 KB</b></div>
          <div class="xt-row r4">
            <span>主色调</span><b><i class="xt-swatch" />#5F8F7B</b>
          </div>
          <div class="xt-copy">
            <span class="xt-copy-a">复制直链</span><span class="xt-copy-b">✓ 已复制</span>
          </div>
        </div>
        <svg class="xt-cursor xt-cursor-b" viewBox="0 0 18 18">
          <path
            d="M3 1.5v13l3.6-3.3 2.5 5.3 2.3-1.1-2.5-5.2h4.9L3 1.5Z"
            fill="#1d1d1f"
            stroke="#fff"
            stroke-width="1.2"
            stroke-linejoin="round"
          />
        </svg>
      </aside>
    </div>
  </div>
</template>

<style scoped>
/*
 * 12 秒时间轴（所有元素共用周期，用关键帧百分比编排，不用 animation-delay）：
 *   3%  光标拖着一张照片从右上进场 → 12% 到达第一个空位（8–13% 空位描边变深）
 *   13% 松手 → 14–22% 进度条走完 → 22% 缩略图出现、对勾弹出；张数 12→13，用量条变长
 *   26–36% 右侧信息：缩略图、文件名，尺寸 / 格式 / 大小 / 主色调逐行滑入
 *   40% 光标从下方进场 → 45% 到主色调色块 → 47% 按下 → 49% 弹起（色块外圈扩散）
 *   50–58% 图库按颜色重排：同色系三张移到第一行，其余变淡；52% 出现「主色调相近 · 3 张」
 *   60% 光标移到「复制直链」→ 64% 按下 → 66% 按钮变「已复制」；67% 提示条弹出，保持到 86%
 *   92–95% 全部淡出 → 96% 在看不见时复位 → 97–100% 回到初始状态
 */
.xt-stage {
  --loop: 12s;
  --gap: 8px;
  position: relative;
  max-width: 1080px;
  margin: 0 auto;
  padding: 0 0 8px;
  text-align: left;
  animation: xt-stage-in 1.4s var(--ease-out) 420ms backwards;
}
@keyframes xt-stage-in {
  from {
    opacity: 0;
    transform: translate3d(0, 48px, 0) scale(0.96);
  }
}
@supports (animation-timeline: view()) {
  .xt-window {
    animation: xt-settle linear both;
    animation-timeline: view();
    animation-range: entry 0% entry 60%;
  }
  @keyframes xt-settle {
    from {
      transform: perspective(1600px) rotateX(10deg) scale(0.94);
    }
    to {
      transform: none;
    }
  }
}

.xt-window {
  position: relative;
  display: grid;
  grid-template-columns: 150px minmax(0, 1fr) 236px;
  grid-template-rows: 40px minmax(0, 1fr);
  height: 440px;
  overflow: hidden;
  border-radius: 22px;
  background: var(--surface);
  box-shadow:
    0 0 0 1px rgba(0, 0, 0, 0.06),
    var(--shadow-lg);
  font-size: 12px;
  line-height: 1.4;
}
.xt-chrome {
  grid-column: 1 / -1;
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 0 16px;
  border-bottom: 1px solid var(--hairline);
  background: var(--surface-soft);
}
.xt-chrome i {
  width: 11px;
  height: 11px;
  border-radius: 50%;
  background: var(--border-strong);
}
.xt-chrome span {
  margin: 0 auto;
  color: var(--faint);
  transform: translateX(-24px);
}
.xt-label {
  margin: 10px 8px 4px;
  color: var(--faint);
  font-size: 10px;
  line-height: 1.4;
}

/* ── 侧栏 ── */
.xt-side {
  display: flex;
  flex-direction: column;
  padding: 14px 10px;
  border-right: 1px solid var(--hairline);
  background: #fafafa;
}
.xt-brand {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 6px 4px;
  font-weight: 600;
}
.xt-brand b {
  width: 18px;
  height: 18px;
  border-radius: 6px;
  background: var(--ink);
}
.xt-nav {
  padding: 6px 10px;
  border-radius: 8px;
  color: var(--muted);
}
.xt-nav.is-active {
  color: var(--ink);
  background: var(--surface);
  box-shadow:
    0 0 0 0.5px rgba(0, 0, 0, 0.04),
    0 2px 6px rgba(0, 0, 0, 0.08);
  font-weight: 600;
}
.xt-usage {
  margin-top: auto;
  padding: 0 6px;
}
.xt-usage p {
  margin: 0 0 6px;
  color: var(--faint);
  font-size: 10px;
  line-height: 1.4;
}
.xt-bar {
  height: 4px;
  overflow: hidden;
  border-radius: 2px;
  background: var(--border);
}
.xt-bar i {
  display: block;
  width: 38%;
  height: 100%;
  border-radius: 2px;
  background: var(--ink);
  animation: xt-bar var(--loop) var(--ease-out) infinite;
}
@keyframes xt-bar {
  0%,
  22% {
    width: 38%;
  }
  28%,
  95% {
    width: 47%;
  }
  97%,
  100% {
    width: 38%;
  }
}

/* ── 主区：标题、工具条、图库 ── */
.xt-main {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-width: 0;
  padding: 16px 18px 18px;
}
.xt-head {
  display: flex;
  align-items: baseline;
  gap: 10px;
}
.xt-head strong {
  font-size: 16px;
  letter-spacing: -0.02em;
}
.xt-count {
  position: relative;
  display: inline-block;
  width: 40px;
  color: var(--faint);
}
.xt-count em {
  font-style: normal;
}
.xt-count-a {
  animation: xt-count-a var(--loop) linear infinite;
}
.xt-count-b {
  position: absolute;
  left: 0;
  opacity: 0;
  animation: xt-count-b var(--loop) linear infinite;
}
@keyframes xt-count-a {
  0%,
  22% {
    opacity: 1;
  }
  23%,
  96% {
    opacity: 0;
  }
  97%,
  100% {
    opacity: 1;
  }
}
@keyframes xt-count-b {
  0%,
  22% {
    opacity: 0;
    transform: translateY(6px);
  }
  24%,
  95% {
    opacity: 1;
    transform: none;
  }
  96%,
  100% {
    opacity: 0;
  }
}
.xt-tools {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}
.xt-search {
  flex: 0 1 180px;
  min-width: 0;
  overflow: hidden;
  padding: 7px 14px;
  border-radius: 999px;
  color: var(--faint);
  background: rgba(0, 0, 0, 0.04);
  white-space: nowrap;
}
.xt-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 12px;
  border-radius: 999px;
  color: #ffffff;
  background: var(--ink);
  white-space: nowrap;
  opacity: 0;
  animation: xt-chip var(--loop) var(--ease-spring) infinite;
}
.xt-chip i {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #5f8f7b;
  box-shadow: 0 0 0 1.5px rgba(255, 255, 255, 0.7);
}
@keyframes xt-chip {
  0%,
  52% {
    opacity: 0;
    transform: scale(0.86);
  }
  56%,
  92% {
    opacity: 1;
    transform: none;
  }
  95%,
  100% {
    opacity: 0;
  }
}
.xt-upload {
  margin-left: auto;
  padding: 6px 14px;
  border-radius: 999px;
  color: #ffffff;
  background: var(--ink);
  white-space: nowrap;
}

/* 图库：3 列 × 2 行；整体在 92–97% 淡出淡入，期间把重排复位 */
.xt-grid {
  display: grid;
  flex: 1;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  grid-template-rows: repeat(2, minmax(0, 1fr));
  gap: var(--gap);
  min-height: 0;
  animation: xt-grid var(--loop) linear infinite;
}
@keyframes xt-grid {
  0%,
  92% {
    opacity: 1;
  }
  95%,
  97% {
    opacity: 0;
  }
  100% {
    opacity: 1;
  }
}
.xt-slot,
.xt-tile {
  position: relative;
  min-width: 0;
  min-height: 0;
}
.xt-tile {
  animation: var(--loop) var(--ease-in-out) infinite;
}
.xt-tile > .xt-art,
.xt-slot > .xt-new {
  position: absolute;
  inset: 0;
}

/* 图片：只用渐变和裁切拼出「天空 + 山 + 太阳」，颜色留给图片本身 */
.xt-art {
  --sky: #e6ece9;
  --far: #a9c2b6;
  --near: #5f8f7b;
  position: relative;
  overflow: hidden;
  border-radius: 10px;
  background: linear-gradient(180deg, var(--sky) 0%, #ffffff 100%);
}
.xt-art::before,
.xt-art::after {
  position: absolute;
  inset: 0;
  content: '';
}
.xt-art::before {
  background: var(--far);
  clip-path: polygon(0 100%, 0 62%, 22% 44%, 40% 58%, 62% 36%, 84% 54%, 100% 46%, 100% 100%);
}
.xt-art::after {
  background: var(--near);
  clip-path: polygon(0 100%, 0 80%, 28% 64%, 52% 78%, 74% 60%, 100% 74%, 100% 100%);
}
.a1 {
  --sky: #f5e7db;
  --far: #e4b894;
  --near: #c7784a;
}
.a2 {
  --sky: #e3eaf3;
  --far: #a9bcd6;
  --near: #5d7ea8;
}
.a3 {
  --sky: #e8eee2;
  --far: #b7cba8;
  --near: #6c9459;
}
.a4 {
  --sky: #ece8f2;
  --far: #c3b9d6;
  --near: #84779f;
}
.a5 {
  --sky: #e2eeec;
  --far: #a4c8c1;
  --near: #4f8a80;
}

/* 第一个格子：空位 → 拖入高亮 → 进度条 → 新图片 + 对勾 */
.xt-drop {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  border-radius: 10px;
  color: var(--faint);
  background: rgba(0, 0, 0, 0.025);
  box-shadow: inset 0 0 0 1.5px var(--border-strong);
  animation: xt-drop var(--loop) var(--ease-out) infinite;
}
@keyframes xt-drop {
  0%,
  8% {
    opacity: 1;
    transform: none;
    box-shadow: inset 0 0 0 1.5px var(--border-strong);
  }
  11%,
  13% {
    opacity: 1;
    transform: scale(1.03);
    background: rgba(0, 0, 0, 0.06);
    box-shadow: inset 0 0 0 1.5px var(--ink);
  }
  16%,
  96% {
    opacity: 0;
    transform: none;
  }
  97%,
  100% {
    opacity: 1;
    transform: none;
  }
}
.xt-new {
  opacity: 0;
  animation: xt-new var(--loop) var(--ease-out) infinite;
}
@keyframes xt-new {
  0%,
  21% {
    opacity: 0;
    transform: scale(0.94);
  }
  25%,
  95% {
    opacity: 1;
    transform: none;
  }
  96%,
  100% {
    opacity: 0;
  }
}
.xt-progress {
  position: absolute;
  right: 14%;
  bottom: 18%;
  left: 14%;
  height: 4px;
  overflow: hidden;
  border-radius: 2px;
  background: rgba(0, 0, 0, 0.08);
  opacity: 0;
  animation: xt-progress var(--loop) linear infinite;
}
.xt-progress i {
  display: block;
  height: 100%;
  border-radius: 2px;
  background: var(--ink);
  animation: xt-progress-fill var(--loop) var(--ease-in-out) infinite;
}
@keyframes xt-progress {
  0%,
  13% {
    opacity: 0;
  }
  14%,
  21% {
    opacity: 1;
  }
  23%,
  100% {
    opacity: 0;
  }
}
@keyframes xt-progress-fill {
  0%,
  14% {
    width: 0;
  }
  21%,
  100% {
    width: 100%;
  }
}
.xt-check {
  position: absolute;
  top: 8px;
  right: 8px;
  display: grid;
  width: 22px;
  height: 22px;
  place-items: center;
  border-radius: 50%;
  color: var(--ink);
  background: #ffffff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.16);
  font-size: 12px;
  opacity: 0;
  animation: xt-check var(--loop) var(--ease-spring) infinite;
}
@keyframes xt-check {
  0%,
  22% {
    opacity: 0;
    transform: scale(0.4);
  }
  25%,
  40% {
    opacity: 1;
    transform: none;
  }
  43%,
  100% {
    opacity: 0;
    transform: scale(0.8);
  }
}
/* 被拖着的照片：从右上方带一点倾斜飞进空位，松手后淡出 */
.xt-ghost {
  position: absolute;
  inset: 0;
  z-index: 2;
  opacity: 0;
  animation: xt-ghost var(--loop) var(--ease-in-out) infinite;
}
.xt-ghost .xt-art {
  height: 100%;
  box-shadow:
    0 0 0 1px rgba(0, 0, 0, 0.06),
    0 18px 40px rgba(0, 0, 0, 0.22);
}
@keyframes xt-ghost {
  0%,
  2% {
    opacity: 0;
    transform: translate(240px, -70px) rotate(8deg) scale(0.8);
  }
  4% {
    opacity: 1;
  }
  12% {
    opacity: 1;
    transform: translate(0, 0) rotate(0deg) scale(0.92);
  }
  13% {
    opacity: 0.9;
    transform: scale(0.96);
  }
  16%,
  100% {
    opacity: 0;
    transform: scale(1);
  }
}

/* 光标（共用样式） */
.xt-cursor {
  position: absolute;
  z-index: 3;
  width: 18px;
  height: 18px;
  opacity: 0;
}
.xt-cursor-a {
  top: 50%;
  left: 50%;
  animation: xt-cursor-a var(--loop) var(--ease-in-out) infinite;
}
@keyframes xt-cursor-a {
  0%,
  2% {
    opacity: 0;
    transform: translate(240px, -70px);
  }
  4% {
    opacity: 1;
  }
  12% {
    transform: translate(0, 0);
  }
  13% {
    transform: translate(0, 0) scale(0.82);
  }
  15% {
    opacity: 1;
    transform: translate(0, 0) scale(1);
  }
  20%,
  100% {
    opacity: 0;
    transform: translate(60px, 50px);
  }
}

/* 图库按颜色重排：同色系（第 1、4、6 格）移到第一行，其余移到第二行并变淡 */
.xt-t1 {
  animation-name: xt-t1;
}
.xt-t2 {
  animation-name: xt-t2;
}
.xt-t3 {
  animation-name: xt-t3;
}
.xt-t4 {
  animation-name: xt-t4;
}
.xt-t5 {
  animation-name: xt-t5;
}
@keyframes xt-t1 {
  0%,
  50% {
    opacity: 1;
    transform: none;
    filter: none;
  }
  58%,
  95% {
    opacity: 0.32;
    transform: translate(calc(-100% - var(--gap)), calc(100% + var(--gap)));
    filter: grayscale(0.7);
  }
  96%,
  100% {
    opacity: 1;
    transform: none;
    filter: none;
  }
}
@keyframes xt-t2 {
  0%,
  50% {
    opacity: 1;
    transform: none;
    filter: none;
  }
  58%,
  95% {
    opacity: 0.32;
    transform: translate(calc(-100% - var(--gap)), calc(100% + var(--gap)));
    filter: grayscale(0.7);
  }
  96%,
  100% {
    opacity: 1;
    transform: none;
    filter: none;
  }
}
@keyframes xt-t3 {
  0%,
  50% {
    transform: none;
  }
  58%,
  95% {
    transform: translate(calc(100% + var(--gap)), calc(-100% - var(--gap)));
  }
  96%,
  100% {
    transform: none;
  }
}
@keyframes xt-t4 {
  0%,
  50% {
    opacity: 1;
    transform: none;
    filter: none;
  }
  58%,
  95% {
    opacity: 0.32;
    transform: translate(calc(100% + var(--gap)), 0);
    filter: grayscale(0.7);
  }
  96%,
  100% {
    opacity: 1;
    transform: none;
    filter: none;
  }
}
@keyframes xt-t5 {
  0%,
  50% {
    transform: none;
  }
  58%,
  95% {
    transform: translate(0, calc(-100% - var(--gap)));
  }
  96%,
  100% {
    transform: none;
  }
}

.xt-toast {
  position: absolute;
  bottom: 26px;
  left: 50%;
  z-index: 4;
  padding: 8px 16px;
  border-radius: 999px;
  color: #ffffff;
  background: var(--glass-dark);
  box-shadow: 0 8px 24px rgba(0, 0, 0, 0.2);
  white-space: nowrap;
  opacity: 0;
  transform: translateX(-50%);
  animation: xt-toast var(--loop) var(--ease-spring) infinite;
}
@keyframes xt-toast {
  0%,
  67% {
    opacity: 0;
    transform: translate(-50%, 12px) scale(0.92);
  }
  71%,
  86% {
    opacity: 1;
    transform: translate(-50%, 0);
  }
  90%,
  100% {
    opacity: 0;
    transform: translate(-50%, 0);
  }
}

/* ── 右侧信息面板：行高固定，光标坐标按它算 ── */
.xt-panel {
  position: relative;
  padding: 14px;
  border-left: 1px solid var(--hairline);
}
.xt-hint {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  margin: 0;
  color: var(--faint);
  animation: xt-hint var(--loop) linear infinite;
}
@keyframes xt-hint {
  0%,
  24% {
    opacity: 1;
  }
  26%,
  96% {
    opacity: 0;
  }
  98%,
  100% {
    opacity: 1;
  }
}
.xt-thumb,
.xt-name,
.xt-row,
.xt-copy {
  opacity: 0;
  animation: var(--loop) var(--ease-out) infinite;
}
.xt-thumb {
  height: 88px;
  margin-bottom: 10px;
  animation-name: xt-in-26;
}
.xt-thumb .xt-art {
  height: 100%;
}
.xt-name {
  height: 20px;
  margin-bottom: 6px;
  font-weight: 600;
  animation-name: xt-in-26;
}
.xt-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 28px;
  border-top: 1px solid var(--border);
  color: var(--faint);
}
.xt-row b {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--ink);
  font-weight: 500;
}
.r1 {
  animation-name: xt-in-29;
}
.r2 {
  animation-name: xt-in-31;
}
.r3 {
  animation-name: xt-in-33;
}
.r4 {
  animation-name: xt-in-35;
}
.xt-copy {
  position: relative;
  height: 32px;
  margin-top: 14px;
  overflow: hidden;
  border-radius: 999px;
  color: #ffffff;
  background: var(--ink);
  animation-name: xt-in-35;
}
.xt-copy span {
  position: absolute;
  inset: 0;
  display: grid;
  place-items: center;
  animation: var(--loop) var(--ease-out) infinite;
}
.xt-copy .xt-copy-a {
  animation-name: xt-copy-a;
}
.xt-copy .xt-copy-b {
  opacity: 0;
  animation-name: xt-copy-b;
}
@keyframes xt-copy-a {
  0%,
  65% {
    opacity: 1;
    transform: none;
  }
  67%,
  100% {
    opacity: 0;
    transform: translateY(-10px);
  }
}
@keyframes xt-copy-b {
  0%,
  65% {
    opacity: 0;
    transform: translateY(10px);
  }
  67%,
  100% {
    opacity: 1;
    transform: none;
  }
}
@keyframes xt-in-26 {
  0%,
  26% {
    opacity: 0;
    transform: translate3d(14px, 0, 0);
  }
  29%,
  92% {
    opacity: 1;
    transform: none;
  }
  97%,
  100% {
    opacity: 0;
  }
}
@keyframes xt-in-29 {
  0%,
  29% {
    opacity: 0;
    transform: translate3d(14px, 0, 0);
  }
  32%,
  92% {
    opacity: 1;
    transform: none;
  }
  97%,
  100% {
    opacity: 0;
  }
}
@keyframes xt-in-31 {
  0%,
  31% {
    opacity: 0;
    transform: translate3d(14px, 0, 0);
  }
  34%,
  92% {
    opacity: 1;
    transform: none;
  }
  97%,
  100% {
    opacity: 0;
  }
}
@keyframes xt-in-33 {
  0%,
  33% {
    opacity: 0;
    transform: translate3d(14px, 0, 0);
  }
  36%,
  92% {
    opacity: 1;
    transform: none;
  }
  97%,
  100% {
    opacity: 0;
  }
}
@keyframes xt-in-35 {
  0%,
  35% {
    opacity: 0;
    transform: translate3d(14px, 0, 0);
  }
  38%,
  92% {
    opacity: 1;
    transform: none;
  }
  97%,
  100% {
    opacity: 0;
  }
}
.xt-swatch {
  position: relative;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  background: #5f8f7b;
}
.xt-swatch::after {
  position: absolute;
  inset: -1px;
  border-radius: 50%;
  box-shadow: 0 0 0 2px #5f8f7b;
  content: '';
  opacity: 0;
  animation: xt-ring var(--loop) var(--ease-out) infinite;
}
@keyframes xt-ring {
  0%,
  47% {
    opacity: 0;
    transform: scale(1);
  }
  48% {
    opacity: 0.8;
  }
  56%,
  100% {
    opacity: 0;
    transform: scale(2.6);
  }
}
/* 光标 B：坐标相对信息面板，色块在 (155, 234)，「复制直链」在 (118, 280) */
.xt-cursor-b {
  top: 0;
  left: 0;
  animation: xt-cursor-b var(--loop) var(--ease-in-out) infinite;
}
@keyframes xt-cursor-b {
  0%,
  40% {
    opacity: 0;
    transform: translate(190px, 440px);
  }
  42% {
    opacity: 1;
  }
  45% {
    transform: translate(155px, 234px);
  }
  47% {
    transform: translate(155px, 234px) scale(0.82);
  }
  49%,
  56% {
    transform: translate(155px, 234px) scale(1);
  }
  62% {
    transform: translate(118px, 280px);
  }
  64% {
    transform: translate(118px, 280px) scale(0.82);
  }
  66% {
    opacity: 1;
    transform: translate(118px, 280px) scale(1);
  }
  72%,
  100% {
    opacity: 0;
    transform: translate(160px, 420px);
  }
}

/* 减少动态效果（系统设置或站内偏好）：直接显示最终状态，隐藏光标、拖拽、进度和提示 */
.is-still,
.is-still * {
  animation: none !important;
}
.is-still .xt-new,
.is-still .xt-chip,
.is-still .xt-thumb,
.is-still .xt-name,
.is-still .xt-row,
.is-still .xt-copy,
.is-still .xt-copy-b,
.is-still .xt-count-b {
  opacity: 1;
}
.is-still .xt-drop,
.is-still .xt-ghost,
.is-still .xt-progress,
.is-still .xt-check,
.is-still .xt-cursor,
.is-still .xt-toast,
.is-still .xt-hint,
.is-still .xt-copy-a,
.is-still .xt-count-a {
  display: none;
}
.is-still .xt-count-b {
  position: static;
}
.is-still .xt-bar i {
  width: 47%;
}
.is-still .xt-t1,
.is-still .xt-t2 {
  opacity: 0.32;
  filter: grayscale(0.7);
  transform: translate(calc(-100% - var(--gap)), calc(100% + var(--gap)));
}
.is-still .xt-t3 {
  transform: translate(calc(100% + var(--gap)), calc(-100% - var(--gap)));
}
.is-still .xt-t4 {
  opacity: 0.32;
  filter: grayscale(0.7);
  transform: translate(calc(100% + var(--gap)), 0);
}
.is-still .xt-t5 {
  transform: translate(0, calc(-100% - var(--gap)));
}

@media (max-width: 1100px) {
  .xt-window {
    grid-template-columns: minmax(0, 1fr) 236px;
  }
  .xt-side {
    display: none;
  }
}
@media (max-width: 720px) {
  .xt-window {
    grid-template-columns: minmax(0, 1fr);
    height: 330px;
  }
  .xt-panel,
  .xt-upload {
    display: none;
  }
  .xt-main {
    padding: 14px;
  }
  .xt-search {
    flex-basis: 120px;
  }
}
@media (max-width: 380px) {
  .xt-search {
    display: none;
  }
}
</style>
