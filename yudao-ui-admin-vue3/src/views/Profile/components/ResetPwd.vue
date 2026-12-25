<template>
  <el-alert
    v-if="!hasPassword"
    type="info"
    :closable="false"
    show-icon
    class="mb-4"
    title="当前账号尚未设置密码（钉钉免登用户），可直接设置新密码；设置后也可使用账号密码登录。"
  />
  <el-form ref="formRef" :model="password" :rules="rules" :label-width="200">
    <el-form-item v-if="hasPassword" :label="t('profile.password.oldPassword')" prop="oldPassword">
      <InputPassword v-model="password.oldPassword" />
    </el-form-item>
    <el-form-item :label="t('profile.password.newPassword')" prop="newPassword">
      <InputPassword v-model="password.newPassword" strength />
    </el-form-item>
    <el-form-item :label="t('profile.password.confirmPassword')" prop="confirmPassword">
      <InputPassword v-model="password.confirmPassword" strength />
    </el-form-item>
    <el-form-item>
      <el-button type="primary" @click="submit(formRef)">{{ t('common.save') }}</el-button>
      <el-button type="danger" @click="reset(formRef)">{{ t('common.reset') }}</el-button>
    </el-form-item>
  </el-form>
</template>
<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'

import { InputPassword } from '@/components/InputPassword'
import { getUserProfile, updateUserPassword } from '@/api/system/user/profile'

defineOptions({ name: 'ResetPwd' })

const { t } = useI18n()
const message = useMessage()
const formRef = ref<FormInstance>()
const hasPassword = ref(true)
const password = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

onMounted(async () => {
  try {
    const profile = await getUserProfile()
    hasPassword.value = profile?.hasPassword !== false
  } catch (e) {
    hasPassword.value = true
  }
})

// 表单校验
const equalToPassword = (_rule, value, callback) => {
  if (password.newPassword !== value) {
    callback(new Error(t('profile.password.diffPwd')))
  } else {
    callback()
  }
}

const rules = computed<FormRules>(() => ({
  ...(hasPassword.value
    ? {
        oldPassword: [
          { required: true, message: t('profile.password.oldPwdMsg'), trigger: 'blur' },
          { min: 4, max: 16, message: t('profile.password.pwdRules'), trigger: 'blur' }
        ]
      }
    : {}),
  newPassword: [
    { required: true, message: t('profile.password.newPwdMsg'), trigger: 'blur' },
    { min: 4, max: 16, message: t('profile.password.pwdRules'), trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: t('profile.password.cfPwdMsg'), trigger: 'blur' },
    { required: true, validator: equalToPassword, trigger: 'blur' }
  ]
}))

const submit = (formEl: FormInstance | undefined) => {
  if (!formEl) return
  formEl.validate(async (valid) => {
    if (valid) {
      await updateUserPassword(hasPassword.value ? password.oldPassword : undefined, password.newPassword)
      message.success(t('common.updateSuccess'))
      password.oldPassword = ''
      password.newPassword = ''
      password.confirmPassword = ''
    }
  })
}

const reset = (formEl: FormInstance | undefined) => {
  if (!formEl) return
  formEl.resetFields()
}
</script>

<style lang="scss" scoped>
</style>
