import { http, setToken } from './request';

/**
 * 小程序端业务接口集合（与后端控制器一一对应）。
 */

export interface PageResult<T> {
  records: T[];
  total: number;
  page: number;
  size: number;
  totalPages: number;
}

// ---- 用户中心（需求 1） ----
export const userApi = {
  wxLogin: async (code: string) => {
    const result = await http.post<{ token: string; profile: unknown; newlyCreated: boolean }>(
      '/user/wx-login',
      { code }
    );
    setToken(result.token);
    return result;
  },
  bindPhone: (tenantId: number, phone: string, codeMsg: string) =>
    http.post('/user/bind-phone', { tenantId, phone, code: codeMsg }),
  updateProfile: (body: Record<string, unknown>) => http.put('/user/profile', body),
  realname: (tenantId: number, name: string, idCard: string) =>
    http.post('/user/realname', { tenantId, name, idCard }),
  favorites: (tenantId: number, page = 1, size = 20) =>
    http.get<PageResult<unknown>>('/user/favorites', { tenantId, page, size }),
  addFavorite: (listingId: number) => http.post(`/user/favorites/${listingId}`),
  removeFavorite: (listingId: number) => http.post(`/user/favorites/${listingId}/remove`)
};

// ---- 房源（需求 2） ----
export interface Listing {
  id: number;
  title?: string;
  district?: string;
  address?: string;
  price?: number;
  layout?: string;
  rentType?: string;
  status: string;
}

export const listingApi = {
  search: (body: Record<string, unknown>) => http.post<PageResult<Listing>>('/listings/search', body),
  detail: (id: number) => http.get<Listing>(`/listings/${id}`),
  map: (params: { minLng: number; maxLng: number; minLat: number; maxLat: number }) =>
    http.get<unknown[]>('/listings/map', params),
  keyword: (keyword: string, page = 1, size = 20) =>
    http.get<PageResult<Listing>>('/listings/keyword', { keyword, page, size })
};

// ---- 带看（需求 3/7） ----
export const viewingApi = {
  reserve: (tenantId: number, listingId: number, expectTime: string) =>
    http.post('/viewings', { tenantId, listingId, expectTime }),
  cancel: (id: number, tenantId: number) => http.post(`/viewings/${id}/cancel`, null, { tenantId }),
  mine: (tenantId: number, page = 1, size = 20) =>
    http.get<PageResult<unknown>>('/viewings/mine', { tenantId, page, size }),
  agentList: (agentId: number, page = 1, size = 20) =>
    http.get<PageResult<unknown>>('/agent/viewings', { agentId, page, size }),
  confirm: (id: number, agentId: number) => http.post(`/agent/viewings/${id}/confirm`, null, { agentId }),
  reschedule: (id: number, agentId: number, newExpectTime: string) =>
    http.post(`/agent/viewings/${id}/reschedule`, { agentId, newExpectTime }),
  feedback: (id: number, agentId: number, feedback: string, dealt: boolean) =>
    http.post(`/agent/viewings/${id}/feedback`, { agentId, feedback, dealt })
};

// ---- 支付（需求 4） ----
export const payApi = {
  prepay: (orderId: number, amount: number) => http.post('/pay/prepay', { orderId, amount }),
  records: (orderId: number, page = 1, size = 20) =>
    http.get<PageResult<unknown>>('/pay/records', { orderId, page, size })
};

// ---- 客服（需求 4.6/4.7） ----
export const customerApi = {
  createTicket: (tenantId: number, content: string) =>
    http.post('/customer/tickets', { tenantId, content }),
  openConsultation: (tenantId: number, targetId: number) =>
    http.post<string>('/customer/consultations', { tenantId, targetId })
};

// ---- 经纪人（需求 5/6/8） ----
export const agentApi = {
  myListings: (agentId: number, page = 1, size = 20) =>
    http.get<PageResult<Listing>>('/agent/listings', { agentId, page, size }),
  createListing: (body: Record<string, unknown>) => http.post('/agent/listings', body),
  offlineListing: (id: number, agentId: number) =>
    http.post(`/agent/listings/${id}/offline`, null, { agentId }),
  orders: (agentId: number, page = 1, size = 20) =>
    http.get<PageResult<unknown>>('/agent/orders', { agentId, page, size }),
  commissions: (agentId: number) => http.get<unknown[]>('/agent/commissions', { agentId }),
  commissionSummary: (agentId: number) =>
    http.get<{ pendingTotal: number; settledTotal: number }>('/agent/commissions/summary', { agentId })
};
