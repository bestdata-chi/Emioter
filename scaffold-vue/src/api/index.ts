import { httpClient } from './http.ts'
import { createAuthApi } from './auth.ts'
import { createSystemApi } from './system.ts'
import { createPortalApi } from './portal.ts'
import { createDeviceApi } from './device.ts'
import { createDeviceGroupApi } from './deviceGroup.ts'
import { createNetworkApi } from './network.ts'
import { createThingModelApi } from './thingModel.ts'
import { createNotifyApi } from './notify.ts'
import { createSceneApi } from './scene.ts'
import { createAlarmApi } from './alarm.ts'
import { createForwardApi } from './forward.ts'
import { createReportApi } from './report.ts'
import { createPointTypeTemplateApi } from './pointTypeTemplate.ts'

export * from './http.ts'
export * from './auth.ts'
export * from './session.ts'
export * from './system.ts'
export * from './portal.ts'
export * from './device.ts'
export * from './deviceGroup.ts'
export * from './network.ts'
export * from './thingModel.ts'
export * from './notify.ts'
export * from './scene.ts'
export * from './alarm.ts'
export * from './forward.ts'
export * from './report.ts'
export * from './pointTypeTemplate.ts'

export const authApi = createAuthApi(httpClient)
export const systemApi = createSystemApi(httpClient)
export const portalApi = createPortalApi(httpClient)
export const deviceApi = createDeviceApi(httpClient)
export const deviceGroupApi = createDeviceGroupApi(httpClient)
export const networkApi = createNetworkApi(httpClient)
export const thingModelApi = createThingModelApi(httpClient)
export const notifyApi = createNotifyApi(httpClient)
export const sceneApi = createSceneApi(httpClient)
export const alarmApi = createAlarmApi(httpClient)
export const forwardApi = createForwardApi(httpClient)
export const reportApi = createReportApi(httpClient)
export const pointTypeTemplateApi = createPointTypeTemplateApi(httpClient)
