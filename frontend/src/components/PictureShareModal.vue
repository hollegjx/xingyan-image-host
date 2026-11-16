<template>
  <a-modal :open="open" title="分享图片" :footer="null" @cancel="$emit('update:open', false)">
    <p v-if="picture?.spaceId != null" class="share-note">
      空间里的图片没有公开直链。详情页需登录并拥有空间访问权限。
      <template v-if="canGeneratePrivateLink"
        >你可以生成限时展示图直链；拿到链接的人在有效期内都能查看，成员权限变更不会使已生成的链接失效，请谨慎转发。也可以生成长期直链，撤销前任何人无需登录都能直接查看展示图。</template
      >
      <template v-else>临时直链需由有管理权限的成员生成。</template>
    </p>
    <p v-else-if="picture?.uploadStatus !== 1 || picture?.reviewStatus !== 1" class="share-note">
      这张图片尚未公开，接收者仍需通过权限校验。
    </p>
    <template v-if="link">
      <p>分享这张图片在本站的详情页。</p>
      <label for="picture-share-link">图片链接</label>
      <a-input id="picture-share-link" :value="link" readonly @focus="selectLink" />
      <a-button class="copy-button" :loading="copying" @click="copy">复制链接</a-button>
      <p role="status">{{ copyStatus }}</p>
      <section v-if="canShareLongTerm" class="embed" aria-label="长期分享直链">
        <span class="embed-title">长期直链</span>
        <p class="share-hint">
          图片直接从对象存储加载，国内打开更快；不会过期，撤销后立即失效。替换或删除原图会自动撤销。
        </p>
        <a-skeleton v-if="shareLoading" active :paragraph="{ rows: 1 }" />
        <template v-else-if="share">
          <a-input
            id="picture-long-term-link"
            :value="share.url"
            readonly
            aria-label="长期直链"
            @focus="selectLink"
          />
          <div class="share-actions">
            <a-button @click="copyShare(share.url, '长期直链已复制')">复制直链</a-button>
            <a-button @click="copyShare(shareMarkdown, 'Markdown 已复制')">复制 Markdown</a-button>
            <a-popconfirm
              title="撤销后这条链接立即失效，确定吗？"
              ok-text="撤销"
              cancel-text="取消"
              @confirm="revokeShare"
            >
              <a-button danger :loading="shareBusy === 'revoke'" :disabled="!!shareBusy">撤销</a-button>
            </a-popconfirm>
          </div>
        </template>
        <a-button v-else type="primary" :loading="shareBusy === 'create'" :disabled="!!shareBusy" @click="createShare"
          >生成长期直链</a-button
        >
        <p role="status">{{ shareStatus }}</p>
      </section>
      <section
        v-if="canGeneratePrivateLink && picture?.spaceId != null && picture?.uploadStatus === 1"
        class="embed"
        aria-label="私有图片临时直链"
      >
        <label for="private-link-hours">有效期</label>
        <select id="private-link-hours" v-model.number="validHours" @change="clearTemporaryLink">
          <option :value="1">1 小时</option>
          <option :value="24">24 小时</option>
          <option :value="168">7 天</option>
        </select>
        <a-button :loading="generating" @click="generateTemporaryLink">生成临时直链</a-button>
        <template v-if="temporaryUrl">
          <a-input
            id="private-temporary-link"
            :value="temporaryUrl"
            readonly
            aria-label="临时直链"
            @focus="selectLink"
          />
          <p>到期时间：{{ expiresAt }}</p>
          <label for="private-markdown">Markdown</label>
          <a-input
            id="private-markdown"
            :value="temporaryMarkdown"
            readonly
            aria-label="临时直链 Markdown"
            @focus="selectLink"
          />
          <a-button @click="copyTemporaryMarkdown">复制 Markdown</a-button>
          <a-button @click="copyTemporaryLink()">复制临时直链</a-button>
        </template>
        <p role="status">{{ temporaryStatus }}</p>
      </section>
      <!-- 永久直链只针对审核通过的公共图片。 -->
      <section v-if="directUrl" class="embed" aria-label="图片直链与引用">
        <span class="embed-title">直链与引用</span>
        <a-segmented v-model:value="format" :options="formatOptions" block />
        <a-input
          id="picture-embed-code"
          :value="embedCode"
          readonly
          :aria-label="`${formatLabel}代码`"
          @focus="selectLink"
        />
        <a-button class="copy-button" @click="copyEmbed">复制{{ formatLabel }}</a-button>
        <p role="status">{{ embedStatus }}</p>
      </section>
      <div class="qr"><a-qrcode :value="link" :size="200" /></div>
      <p>
        手机扫码查看。{{
          localHost
            ? '当前是本机地址，其他设备通常无法访问；上线后请使用网站域名。'
            : '访问权限与打开链接相同。'
        }}
      </p>
    </template>
    <a-alert v-else type="error" message="无法生成分享链接" />
  </a-modal>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import dayjs from 'dayjs'
import { pictureShareLink } from '@/utils/pictureExtensions'
import { generatePrivatePictureLink } from '@/service/api/picturePublicationController'
import {
  createPictureShare,
  getPictureShare,
  revokePictureShare,
  type PictureShare,
} from '@/service/api/pictureShareController'
const props = defineProps<{
  open: boolean
  picture?: API.PictureVO
  canGeneratePrivateLink?: boolean
}>()
defineEmits<{ 'update:open': [value: boolean] }>()
const copying = ref(false)
const copyStatus = ref('')
const link = computed(() => {
  try {
    return pictureShareLink(props.picture?.id, window.location.origin, import.meta.env.BASE_URL)
  } catch {
    return ''
  }
})
const localHost = computed(() =>
  ['localhost', '127.0.0.1', '[::1]'].includes(window.location.hostname),
)
type EmbedFormat = 'url' | 'markdown' | 'html' | 'bbcode'
const formatOptions: { label: string; value: EmbedFormat }[] = [
  { label: '直链', value: 'url' },
  { label: 'Markdown', value: 'markdown' },
  { label: 'HTML', value: 'html' },
  { label: 'BBCode', value: 'bbcode' },
]
const format = ref<EmbedFormat>('url')
const embedStatus = ref('')
const validHours = ref(1)
const temporaryUrl = ref('')
const expiresAt = ref('')
const generating = ref(false)
const temporaryStatus = ref('')
let temporarySequence = 0
function clearTemporaryLink() {
  temporarySequence++
  temporaryUrl.value = ''
  expiresAt.value = ''
  temporaryStatus.value = ''
  generating.value = false
}
watch(() => [props.open, props.picture?.id, props.canGeneratePrivateLink], clearTemporaryLink)
async function generateTemporaryLink() {
  if (!props.open || !props.canGeneratePrivateLink || !props.picture?.id || generating.value) return
  clearTemporaryLink()
  const ticket = temporarySequence
  generating.value = true
  try {
    const result = await generatePrivatePictureLink(props.picture.id, validHours.value)
    if (ticket !== temporarySequence) return
    if (result.code !== 0 || !result.data?.url) {
      temporaryStatus.value = result.message || '生成失败，请重试'
      return
    }
    temporaryUrl.value = result.data.url
    expiresAt.value = dayjs(result.data.expiresAt).format('YYYY-MM-DD HH:mm')
  } catch {
    if (ticket === temporarySequence) temporaryStatus.value = '生成失败，请重试'
  } finally {
    if (ticket === temporarySequence) generating.value = false
  }
}
const temporaryMarkdown = computed(
  () => `![${(props.picture?.name || '图片').replace(/[\[\]\r\n]/g, '')}](${temporaryUrl.value})`,
)
async function copyTemporaryMarkdown() {
  await copyTemporaryLink(true)
}
async function copyTemporaryLink(markdown = false) {
  const value = markdown === true ? temporaryMarkdown.value : temporaryUrl.value
  const ticket = temporarySequence
  if (!value) return
  try {
    await navigator.clipboard.writeText(value)
    if (ticket === temporarySequence)
      temporaryStatus.value = markdown === true ? 'Markdown 已复制' : '临时直链已复制'
  } catch {
    if (ticket === temporarySequence) temporaryStatus.value = '自动复制失败，请手动复制'
  }
}
// 长期直链：公共桶随机路径副本，仅个人空间主人或团队管理员可管理。
const canShareLongTerm = computed(
  () =>
    !!props.canGeneratePrivateLink &&
    props.picture?.spaceId != null &&
    props.picture?.uploadStatus === 1,
)
const share = ref<PictureShare | null>(null)
const shareLoading = ref(false)
const shareBusy = ref<'' | 'create' | 'revoke'>('')
const shareStatus = ref('')
let shareSequence = 0
async function loadShare() {
  const ticket = ++shareSequence
  share.value = null
  shareStatus.value = ''
  shareBusy.value = ''
  if (!props.open || !canShareLongTerm.value || !props.picture?.id) {
    shareLoading.value = false
    return
  }
  shareLoading.value = true
  try {
    const result = await getPictureShare(props.picture.id)
    if (ticket !== shareSequence) return
    if (result.code !== 0) shareStatus.value = result.message || '读取分享状态失败'
    else share.value = result.data || null
  } catch {
    if (ticket === shareSequence) shareStatus.value = '读取分享状态失败，请重试'
  } finally {
    if (ticket === shareSequence) shareLoading.value = false
  }
}
watch(() => [props.open, props.picture?.id, canShareLongTerm.value], loadShare, { immediate: true })
async function createShare() {
  if (!props.picture?.id || shareBusy.value) return
  const ticket = shareSequence
  shareBusy.value = 'create'
  shareStatus.value = ''
  try {
    const result = await createPictureShare(props.picture.id)
    if (ticket !== shareSequence) return
    if (result.code !== 0 || !result.data?.url) shareStatus.value = result.message || '生成失败，请重试'
    else {
      share.value = result.data
      shareStatus.value = '已生成长期直链'
    }
  } catch {
    if (ticket === shareSequence) shareStatus.value = '生成失败，请重试'
  } finally {
    if (ticket === shareSequence) shareBusy.value = ''
  }
}
async function revokeShare() {
  if (!props.picture?.id || shareBusy.value) return
  const ticket = shareSequence
  shareBusy.value = 'revoke'
  shareStatus.value = ''
  try {
    const result = await revokePictureShare(props.picture.id)
    if (ticket !== shareSequence) return
    if (result.code !== 0) shareStatus.value = result.message || '撤销失败，请重试'
    else {
      share.value = null
      shareStatus.value = '已撤销，链接已失效'
    }
  } catch {
    if (ticket === shareSequence) shareStatus.value = '撤销失败，请重试'
  } finally {
    if (ticket === shareSequence) shareBusy.value = ''
  }
}
const shareMarkdown = computed(
  () => `![${(props.picture?.name || '图片').replace(/[[\]\r\n]/g, '')}](${share.value?.url || ''})`,
)
async function copyShare(value: string, done: string) {
  const ticket = shareSequence
  try {
    if (!navigator.clipboard?.writeText) throw new Error('clipboard unavailable')
    await navigator.clipboard.writeText(value)
    if (ticket === shareSequence) shareStatus.value = done
  } catch {
    if (ticket === shareSequence) shareStatus.value = '自动复制失败，请手动复制'
  }
}
const formatLabel = computed(() => formatOptions.find((o) => o.value === format.value)!.label)
const directUrl = computed(() => {
  const picture = props.picture
  if (
    !picture ||
    picture.spaceId != null ||
    picture.uploadStatus !== 1 ||
    picture.reviewStatus !== 1
  )
    return ''
  try {
    const url = new URL(picture.url || '')
    return url.protocol === 'https:' || url.protocol === 'http:' ? url.href : ''
  } catch {
    return ''
  }
})
const embedCode = computed(() => {
  const url = directUrl.value
  const name = props.picture?.name || '图片'
  if (format.value === 'markdown') return `![${name.replace(/[[\]]/g, '')}](${url})`
  if (format.value === 'html') {
    const alt = name.replace(
      /[&<>"]/g,
      (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]!,
    )
    return `<img src="${url}" alt="${alt}" />`
  }
  if (format.value === 'bbcode') return `[img]${url}[/img]`
  return url
})
watch(
  () => [props.open, props.picture?.id],
  () => {
    copyStatus.value = ''
    embedStatus.value = ''
  },
)
watch(format, () => {
  embedStatus.value = ''
})
async function copyEmbed() {
  const value = embedCode.value
  try {
    if (!navigator.clipboard?.writeText) throw new Error('clipboard unavailable')
    await navigator.clipboard.writeText(value)
    if (value === embedCode.value && props.open) embedStatus.value = `${formatLabel.value}已复制`
  } catch {
    if (value === embedCode.value && props.open)
      embedStatus.value = '自动复制失败，请选中上方内容手动复制'
  }
}
function selectLink(event: FocusEvent) {
  ;(event.target as HTMLInputElement)?.select()
}
async function copy() {
  if (!link.value || copying.value) return
  copying.value = true
  const value = link.value
  try {
    if (!navigator.clipboard?.writeText) throw new Error('clipboard unavailable')
    await navigator.clipboard.writeText(value)
    if (value === link.value && props.open) copyStatus.value = '链接已复制'
  } catch {
    if (value === link.value && props.open)
      copyStatus.value = '自动复制失败，请选中上方链接手动复制'
  } finally {
    copying.value = false
  }
}
</script>

<style scoped>
.share-note {
  background: var(--bg-soft, #f5f6f7);
  color: var(--muted);
  padding: 12px;
  border-radius: 8px;
  line-height: 1.6;
}
p[role='status'] {
  min-height: 24px;
  margin: 4px 0;
}

.copy-button {
  margin-top: 12px;
}
.embed {
  display: grid;
  gap: 10px;
  margin-top: 8px;
  padding-top: 16px;
  border-top: 1px solid var(--line);
}
.embed-title {
  color: var(--muted);
  font-size: 12px;
  letter-spacing: 0.08em;
}
.embed .copy-button {
  justify-self: start;
  margin-top: 0;
}
.embed p {
  margin: 0;
}
.share-hint {
  color: var(--muted);
  font-size: 13px;
  line-height: 1.6;
}
.share-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
.qr {
  display: flex;
  justify-content: center;
  margin: 16px 0;
}
</style>
