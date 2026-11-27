import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import Share from '../PictureShareModal.vue'

const api = vi.hoisted(() => ({ get: vi.fn(), create: vi.fn(), revoke: vi.fn(), link: vi.fn() }))
vi.mock('@/service/api/picturePublicationController', () => ({ generatePrivatePictureLink: api.link }))
vi.mock('@/service/api/pictureShareController', () => ({
  getPictureShare: api.get,
  createPictureShare: api.create,
  revokePictureShare: api.revoke,
}))

const stubs = {
  'a-modal': { template: '<div><slot /></div>' },
  'a-alert': { props: ['message'], template: '<p>{{ message }}</p>' },
  'a-button': { template: '<button><slot /></button>' },
  'a-input': { props: ['value'], template: '<input :value="value" />' },
  'a-skeleton': { template: '<div class="skeleton" />' },
  'a-popconfirm': {
    emits: ['confirm'],
    template: `<span><slot /><button class="confirm" @click="$emit('confirm')">确认撤销</button></span>`,
  },
  'a-qrcode': true,
  'a-segmented': true,
}
const global = { stubs }
const picture = { id: '9007199254740997', spaceId: '10', uploadStatus: 1, name: '雪山' }
const shareUrl = 'https://public-1.cos.ap-nanjing.myqcloud.com/public/share/' + 'a'.repeat(64) + '.webp'
const button = (w: ReturnType<typeof mount>, text: string) => w.findAll('button').find((b) => b.text() === text)
const linkInput = (w: ReturnType<typeof mount>) => w.find('#picture-long-term-link')

beforeEach(() => vi.resetAllMocks())
afterEach(() => vi.unstubAllGlobals())

describe('long-term share link', () => {
  it('is hidden and never requested without management permission or for public pictures', async () => {
    mount(Share, { props: { open: true, picture, canGeneratePrivateLink: false }, global })
    mount(Share, { props: { open: true, picture: { id: '1', uploadStatus: 1, reviewStatus: 1 }, canGeneratePrivateLink: true }, global })
    mount(Share, { props: { open: true, picture: { ...picture, uploadStatus: 0 }, canGeneratePrivateLink: true }, global })
    await flushPromises()
    expect(api.get).not.toHaveBeenCalled()
  })

  it('generates only after an explicit click and offers copy formats', async () => {
    api.get.mockResolvedValue({ code: 0, data: null })
    api.create.mockResolvedValue({ code: 0, data: { pictureId: picture.id, spaceId: '10', url: shareUrl } })
    const writeText = vi.fn().mockResolvedValue(undefined)
    vi.stubGlobal('navigator', { clipboard: { writeText } })
    const w = mount(Share, { props: { open: true, picture, canGeneratePrivateLink: true }, global })
    await flushPromises()
    expect(api.get).toHaveBeenCalledWith(picture.id)
    expect(api.create).not.toHaveBeenCalled()
    expect(linkInput(w).exists()).toBe(false)
    await button(w, '生成长期直链')!.trigger('click')
    await flushPromises()
    expect(api.create).toHaveBeenCalledWith(picture.id)
    expect((linkInput(w).element as HTMLInputElement).value).toBe(shareUrl)
    await button(w, '复制 Markdown')!.trigger('click')
    await flushPromises()
    expect(writeText).toHaveBeenLastCalledWith(`![雪山](${shareUrl})`)
    expect(w.text()).toContain('Markdown 已复制')
  })

  it('shows an existing link and revokes it after confirmation', async () => {
    api.get.mockResolvedValue({ code: 0, data: { pictureId: picture.id, spaceId: '10', url: shareUrl } })
    api.revoke.mockResolvedValue({ code: 0, data: true })
    const w = mount(Share, { props: { open: true, picture, canGeneratePrivateLink: true }, global })
    await flushPromises()
    expect((linkInput(w).element as HTMLInputElement).value).toBe(shareUrl)
    expect(api.revoke).not.toHaveBeenCalled()
    await w.get('button.confirm').trigger('click')
    await flushPromises()
    expect(api.revoke).toHaveBeenCalledWith(picture.id)
    expect(linkInput(w).exists()).toBe(false)
    expect(w.text()).toContain('已撤销，链接已失效')
    expect(button(w, '生成长期直链')).toBeTruthy()
  })

  it('keeps the link when the server refuses to revoke', async () => {
    api.get.mockResolvedValue({ code: 0, data: { pictureId: picture.id, spaceId: '10', url: shareUrl } })
    api.revoke.mockResolvedValue({ code: 40101, message: '仅空间主人或团队管理员可执行此操作' })
    const w = mount(Share, { props: { open: true, picture, canGeneratePrivateLink: true }, global })
    await flushPromises()
    await w.get('button.confirm').trigger('click')
    await flushPromises()
    expect(linkInput(w).exists()).toBe(true)
    expect(w.text()).toContain('仅空间主人或团队管理员可执行此操作')
  })

  it('ignores a stale lookup after switching pictures', async () => {
    let resolveFirst!: (v: unknown) => void
    api.get
      .mockReturnValueOnce(new Promise((r) => { resolveFirst = r }))
      .mockResolvedValueOnce({ code: 0, data: null })
    const w = mount(Share, { props: { open: true, picture, canGeneratePrivateLink: true }, global })
    await w.setProps({ picture: { ...picture, id: '2' } })
    await flushPromises()
    resolveFirst({ code: 0, data: { pictureId: picture.id, spaceId: '10', url: shareUrl } })
    await flushPromises()
    expect(linkInput(w).exists()).toBe(false)
    expect(button(w, '生成长期直链')).toBeTruthy()
  })

  it('clears the link when the dialog closes', async () => {
    api.get.mockResolvedValue({ code: 0, data: { pictureId: picture.id, spaceId: '10', url: shareUrl } })
    const w = mount(Share, { props: { open: true, picture, canGeneratePrivateLink: true }, global })
    await flushPromises()
    await w.setProps({ open: false })
    await flushPromises()
    expect(linkInput(w).exists()).toBe(false)
  })
})
