import type { SystemUserProfileApi } from '#/api/system/user/profile';

export type WorkbenchUserProfile = SystemUserProfileApi.UserProfileRespVO;

/**
 * 工作台骨架的请求链路探针：复用 system 的用户信息接口，不新建后端模块（D-006）。
 */
export { getUserProfile } from '#/api/system/user/profile';
