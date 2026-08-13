export const inviteChannelConfig = {
  officialAccountName: '',
  replyKeywords: [],
  qrCodeImageUrl: ''
} as const;

export function buildInviteChannelGuide() {
  return '请联系系统管理员获取邀请码';
}

export function buildInviteCodeShareMessage(shareLink: string, inviteCode: string) {
  return [`KnowFlow 邀请码：${inviteCode}`, `注册链接：${shareLink}`].join('\n');
}
