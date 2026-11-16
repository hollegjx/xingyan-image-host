import request from '@/request'

type Result<T> = { code?: number; message?: string; data?: T }

export type PictureShare = {
  pictureId: string
  spaceId: string
  pictureName?: string
  spaceName?: string
  spaceType?: number
  url: string
  createTime?: string
}

export const getPictureShare = (pictureId: string | number) =>
  request<Result<PictureShare | null>>('/api/picture/share/get', {
    method: 'POST',
    data: { pictureId },
  })

export const createPictureShare = (pictureId: string | number) =>
  request<Result<PictureShare>>('/api/picture/share/create', {
    method: 'POST',
    data: { pictureId },
    timeout: 60000,
  })

export const revokePictureShare = (pictureId: string | number) =>
  request<Result<boolean>>('/api/picture/share/revoke', {
    method: 'POST',
    data: { pictureId },
  })

export const listMyPictureShares = (current: number, pageSize = 10) =>
  request<Result<{ records?: PictureShare[]; total?: string | number }>>('/api/picture/share/list/my', {
    method: 'POST',
    data: { current, pageSize },
  })
