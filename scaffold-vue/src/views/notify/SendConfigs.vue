<script setup lang="ts">
import {onMounted, reactive, ref} from 'vue'
import {Field, PageHeader, TextInput} from '@/components/ui'
import {PermissionButton} from '@/components/business'
import {notifyApi, type NotifyConfigGroup} from '@/api'
import {pushToast, toastError} from '@/composables/toast'

const groups = ref<NotifyConfigGroup[]>([])
const loading = ref(false)
const saving = ref(false)
const draft = reactive<Record<string, string>>({})

onMounted(load)

async function load() {
  loading.value = true
  try {
    groups.value = await notifyApi.config()
    for (const group of groups.value) {
      for (const field of group.fields) draft[field.key] = field.value
    }
  } catch (error) {
    toastError(error, '发送配置读取失败')
  } finally {
    loading.value = false
  }
}

async function save() {
  saving.value = true
  try {
    await notifyApi.saveConfig({...draft})
    pushToast('发送配置已保存，密钥类未填写的项保持原值')
    await load()
  } catch (error) {
    toastError(error, '发送配置保存失败')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="page">
    <PageHeader title="发送配置" desc="短信平台与发件邮箱的账号密钥；环境变量同名的值优先于此处，且不可在此修改。">
      <PermissionButton perm="notify:config:edit" variant="primary" icon="check" :disabled="loading" @click="save">
        {{ saving ? '保存中…' : '保存配置' }}
      </PermissionButton>
    </PageHeader>
    <p v-if="loading" class="config-note">正在加载配置…</p>
    <section v-for="group in groups" :key="group.key" class="config-group m-surface">
      <h2 class="config-title">{{ group.label }}</h2>
      <div class="config-fields">
        <Field v-for="field in group.fields" :key="field.key" :label="field.name" :hint="field.remark ?? undefined">
          <TextInput
            v-model="draft[field.key]"
            :type="field.type"
            :disabled="field.fromEnv"
            :placeholder="field.fromEnv ? '由环境变量控制' : field.masked ? '留空保持原值' : '未配置'"
            :autocomplete="field.type === 'password' ? 'new-password' : 'off'"
          />
          <span v-if="field.fromEnv" class="config-env">环境变量控制，不可在此修改</span>
          <span v-else-if="field.masked" class="config-masked">已配置（值已隐藏），留空或保持占位符即不改</span>
          <span v-else class="config-empty">未配置</span>
        </Field>
      </div>
    </section>
    <p class="config-note">提示：163 / QQ 邮箱需先在邮箱设置中开启 SMTP 服务并使用授权码；腾讯云短信需要 SmsSdkAppId。</p>
  </div>
</template>

<style scoped>
.config-group { margin-top: 18px; padding: 20px 24px; }
.config-title { margin: 0 0 14px; font-size: 15px; font-weight: 600; color: var(--ink); }
.config-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px 24px; }
.config-fields :deep(.field) { margin: 0; }
.config-env, .config-masked, .config-empty { display: inline-block; margin-top: 4px; font-size: 12px; }
.config-env { color: var(--warn, #b7791f); }
.config-masked { color: var(--ink-muted); }
.config-empty { color: var(--ink-faint); opacity: .7; }
.config-note { margin: 14px 4px 0; font-size: 13px; color: var(--ink-muted); }
@media (max-width: 760px) { .config-fields { grid-template-columns: 1fr; } }
</style>
