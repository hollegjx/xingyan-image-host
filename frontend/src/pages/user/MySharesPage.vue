<template>
  <div class="shares-page" :aria-busy="loading">
    <PageHeader
      title="我的分享"
      eyebrow="分享 · 随时收回"
      description="个人空间和你管理的团队空间里，已生成长期直链的图片。任何拿到链接的人都能直接查看，撤销后链接立即失效。"
    />
    <a-alert v-if="error" type="error" :message="error" show-icon>
      <template #action><a-button @click="load">重新加载</a-button></template>
    </a-alert>
    <a-skeleton v-else-if="loading" active />
    <a-empty v-else-if="!shares.length" description="还没有分享。在空间图片的「分享」里可以生成长期直链。">
      <a-button type="primary" @click="router.push('/space/mine')">前往我的空间</a-button>
    </a-empty>
    <div v-else class="shares-grid">
      <article v-for="share in shares" :key="share.pictureId" class="share-card">
        <a :href="share.url" target="_blank" rel="noopener noreferrer" class="share-preview">
          <img :src="share.url" :alt="share.pictureName || '已分享图片'" loading="lazy" referrerpolicy="no-referrer" />
        </a>
        <div class="share-body">
          <router-link :to="`/picture/${share.pictureId}`" class="share-title">
            {{ share.pictureName || '未命名图片' }}
          </router-link>
          <p class="share-meta">
            {{ share.spaceType === 1 ? '团队' : '个人' }} · {{ share.spaceName || '空间' }}
            <template v-if="share.createTime"> · {{ dayjs(share.createTime).format('YYYY-MM-DD HH:mm') }}</template>
          </p>
          <a-input :value="share.url" readonly :aria-label="`${share.pictureName || '图片'} 的分享直链`" @focus="select" />
          <div class="share-actions">
            <a-button @click="copy(share.url, '直链已复制')">复制直链</a-button>
            <a-button @click="copy(markdown(share), 'Markdown 已复制')">复制 Markdown</a-button>
            <a-popconfirm
              title="撤销后这条链接立即失效，确定吗？"
              ok-text="撤销"
              cancel-text="取消"
              @confirm="revoke(share)"
            >
              <a-button danger :loading="revoking === share.pictureId" :disabled="!!revoking">撤销</a-button>
            </a-popconfirm>
          </div>
        </div>
      </article>
    </div>
    <a-pagination
      v-if="!error && total > pageSize"
      :current="current"
      :page-size="pageSize"
      :total="total"
      :show-size-changer="false"
      @change="changePage"
    />
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import dayjs from 'dayjs'
import { message } from 'ant-design-vue'
import PageHeader from '@/components/PageHeader.vue'
import {
  listMyPictureShares,
  revokePictureShare,
  type PictureShare,
} from '@/service/api/pictureShareController'

const router = useRouter()
const shares = ref<PictureShare[]>([])
const total = ref(0)
const current = ref(1)
const pageSize = 10
const loading = ref(false)
const error = ref('')
const revoking = ref('')
let sequence = 0

async function load() {
  const ticket = ++sequence
  loading.value = true
  error.value = ''
  try {
    const result = await listMyPictureShares(current.value, pageSize)
    if (ticket !== sequence) return
    if (result.code !== 0 || !result.data) throw new Error(result.message || '获取分享失败')
    shares.value = result.data.records || []
    total.value = Number(result.data.total || 0)
    const lastPage = Math.max(1, Math.ceil(total.value / pageSize))
    if (current.value > lastPage) {
      current.value = lastPage
      await load()
    }
  } catch (e) {
    if (ticket === sequence) error.value = e instanceof Error ? e.message : '获取分享失败，请重试'
  } finally {
    if (ticket === sequence) loading.value = false
  }
}

function changePage(page: number) {
  current.value = page
  void load()
}

function markdown(share: PictureShare) {
  return `![${(share.pictureName || '图片').replace(/[[\]\r\n]/g, '')}](${share.url})`
}

async function copy(value: string, done: string) {
  try {
    if (!navigator.clipboard?.writeText) throw new Error('clipboard unavailable')
    await navigator.clipboard.writeText(value)
    message.success(done)
  } catch {
    message.warning('自动复制失败，请手动选中复制')
  }
}

function select(event: FocusEvent) {
  ;(event.target as HTMLInputElement)?.select()
}

async function revoke(share: PictureShare) {
  if (revoking.value) return
  revoking.value = share.pictureId
  try {
    const result = await revokePictureShare(share.pictureId)
    if (result.code !== 0) throw new Error(result.message || '撤销失败')
    message.success('已撤销，链接已失效')
    await load()
  } catch (e) {
    message.error(e instanceof Error ? e.message : '撤销失败，请重试')
  } finally {
    revoking.value = ''
  }
}

onMounted(load)
onBeforeUnmount(() => {
  sequence++
})
</script>

<style scoped>
.shares-page {
  max-width: 1280px;
  margin: 0 auto;
}
.shares-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(100%, 320px), 1fr));
  gap: 24px;
  margin-bottom: 28px;
}
.share-card {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--line);
  border-radius: 20px;
  overflow: hidden;
  background: var(--surface, #fff);
}
.share-preview {
  display: block;
  aspect-ratio: 4 / 3;
  background: var(--bg-soft, #f5f6f7);
}
.share-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}
.share-body {
  display: grid;
  gap: 10px;
  padding: 16px;
}
.share-title {
  font-weight: 600;
  color: inherit;
}
.share-meta {
  margin: 0;
  color: var(--muted);
  font-size: 13px;
}
.share-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
