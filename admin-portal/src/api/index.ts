import { get, post, put } from './client';

/**
 * 通用分页结果（与后端 PageResult 对应）。
 */
export interface PageResult<T> {
  records: T[];
  total: number;
  page: number;
  size: number;
  totalPages: number;
}

// ====================== 用户管理（需求 9） ======================

export interface Tenant {
  id: number;
  openid?: string;
  nickname?: string;
  avatarUrl?: string;
  realnameVerified?: boolean;
  status: string;
}

export interface Agent {
  id: number;
  name: string;
  staffNo: string;
  store?: string;
  qualifyStatus: string;
  rejectReason?: string;
  status: string;
}

export const userAdminApi = {
  pageTenants: (params: { nickname?: string; status?: string; page?: number; size?: number }) =>
    get<PageResult<Tenant>>('/admin/users/tenants', params),
  disableTenant: (id: number, operatorId: number) =>
    post<Tenant>(`/admin/users/tenants/${id}/disable`, null, { operatorId }),
  enableTenant: (id: number, operatorId: number) =>
    post<Tenant>(`/admin/users/tenants/${id}/enable`, null, { operatorId }),
  approveAgent: (id: number, operatorId: number) =>
    post<Agent>(`/admin/users/agents/${id}/approve`, null, { operatorId }),
  rejectAgent: (id: number, operatorId: number, reason: string) =>
    post<Agent>(`/admin/users/agents/${id}/reject`, { reason }, { operatorId })
};

// ====================== 房源审核（需求 10） ======================

export interface Listing {
  id: number;
  agentId: number;
  title?: string;
  district?: string;
  address?: string;
  price?: number;
  status: string;
  rejectReason?: string;
  featured?: boolean;
}

export const listingApi = {
  pending: (params: { page?: number; size?: number }) =>
    get<PageResult<Listing>>('/admin/listings/pending', params),
  approve: (id: number) => post<Listing>(`/admin/listings/${id}/approve`),
  reject: (id: number, reason: string) => post<Listing>(`/admin/listings/${id}/reject`, { reason }),
  forceOffline: (id: number, reason: string) =>
    post<Listing>(`/admin/listings/${id}/force-offline`, { reason })
};

// ====================== 订单与合同（需求 11） ======================

export interface RentalOrder {
  id: number;
  agentId: number;
  tenantId: number;
  listingId: number;
  amount: number;
  status: string;
  dealTime?: string;
}

export interface Contract {
  id: number;
  orderId: number;
  status: string;
  fileUrl?: string;
}

export const orderApi = {
  adminList: (params: {
    label?: string;
    agentId?: number;
    start?: string;
    end?: string;
    page?: number;
    size?: number;
  }) => get<PageResult<RentalOrder>>('/admin/orders', params),
  detail: (id: number) => get<RentalOrder>(`/admin/orders/${id}`)
};

export const contractApi = {
  list: (params: { status?: string; page?: number; size?: number }) =>
    get<PageResult<Contract>>('/admin/contracts', params),
  download: (id: number) => get<string>(`/contracts/${id}/download`)
};

// ====================== 总账（需求 14） ======================

export interface LedgerEntry {
  id: number;
  sourceType: string;
  sourceId: number;
  entryKind: string;
  amount: number;
  direction: string;
  occurredAt: string;
  reversed: boolean;
  reversalOf?: number;
}

export interface LedgerSummary {
  incomeTotal: number;
  expenseTotal: number;
  net: number;
}

export const ledgerApi = {
  query: (params: { start?: string; end?: string; page?: number; size?: number }) =>
    get<PageResult<LedgerEntry>>('/admin/ledger', params),
  summary: (params: { start?: string; end?: string }) =>
    get<LedgerSummary>('/admin/ledger/summary', params),
  reverse: (id: number) => post<LedgerEntry>(`/admin/ledger/${id}/reverse`)
};

// ====================== 佣金与结算（需求 16） ======================

export interface SettlementSheet {
  id: number;
  agentId: number;
  period: string;
  totalAmount: number;
  status: string;
  paidAt?: string;
}

export const settlementApi = {
  generate: (period: string) => post<SettlementSheet[]>('/admin/settlements', null, { period }),
  payout: (id: number) => post<SettlementSheet>(`/admin/settlements/${id}/payout`),
  list: (params: { status?: string }) => get<SettlementSheet[]>('/admin/settlements', params)
};

// ====================== 多维统计（需求 15） ======================

export interface StatRow {
  groupKey: string;
  dealCount: number;
  dealAmount: number;
  commission: number;
  viewings: number;
}

export interface StatResult {
  rows: StatRow[];
  totalDealCount: number;
  totalDealAmount: number;
  totalCommission: number;
}

export const analyticsApi = {
  byTime: (start: string, end: string, granularity?: string) =>
    post<StatResult>('/admin/analytics/time', null, { start, end, granularity }),
  byRegion: (start: string, end: string) =>
    post<StatResult>('/admin/analytics/region', null, { start, end }),
  byAgent: (start: string, end: string) =>
    post<StatResult>('/admin/analytics/agent', null, { start, end }),
  export: (start: string, end: string, dimension?: string, granularity?: string) =>
    post<StatRow[]>('/admin/analytics/export', null, { start, end, dimension, granularity })
};

// ====================== 收益核算（需求 23） ======================

export interface RevenueSummary {
  byCategory: Record<string, number>;
  total: number;
}

export const revenueApi = {
  summary: (params: { start?: string; end?: string }) =>
    get<RevenueSummary>('/admin/revenue/summary', params),
  addCategory: (name: string) => post<unknown>('/admin/revenue/categories', null, { name })
};

// ====================== 运营管理（需求 12） ======================

export interface Banner {
  id: number;
  imageUrl: string;
  link: string;
  startTime: string;
  endTime: string;
  status: string;
}

export const operationApi = {
  publishBanner: (body: { imageUrl: string; link: string; startTime: string; endTime: string }) =>
    post<Banner>('/admin/operation/banners', body),
  activeBanners: () => get<Banner[]>('/admin/operation/banners/active'),
  offlineBanner: (id: number) => post<Banner>(`/admin/operation/banners/${id}/offline`),
  setFeatured: (listingId: number, order: number) =>
    post<Listing>(`/admin/operation/featured/${listingId}`, null, { order }),
  listFeatured: () => get<Listing[]>('/admin/operation/featured')
};

export { get, post, put };
