const MESSAGE_STATUS = Object.freeze({
  STREAMING: 'STREAMING',
  COMPLETED: 'COMPLETED',
  FAILED: 'FAILED',
  CANCELLED: 'CANCELLED'
});

export function createInitialState() {
  return {
    phase: 'EMPTY',
    conversationId: null,
    messages: [],
    attachments: [],
    agentStatus: null,
    activeAssistantId: null,
    error: null
  };
}

export function setAttachments(state, attachments) {
  return {...state, attachments: [...(attachments ?? [])]};
}

export function readyAttachmentIds(state) {
  return state.attachments
    .filter(attachment => attachment.status === 'READY')
    .map(attachment => String(attachment.id));
}

// 解析完成的附件状态：用于判断待发送图片是否仍需等待
const FINAL_IMAGE_STATUSES = Object.freeze(new Set(['READY', 'FAILED']));

// 是否有待发送图片仍处于解析中（UPLOADING/PROCESSING）。
// 用于在解析期间锁定发送按钮，避免半成品图片被一起发出。
export function hasUnreadyPendingImage(pendingImages) {
  if (!Array.isArray(pendingImages) || pendingImages.length === 0) return false;
  return pendingImages.some(image => !FINAL_IMAGE_STATUSES.has(image.status));
}

export function canSend(state, value) {
  return state.phase !== 'STREAMING' && Boolean(value?.trim());
}

export function beginSend(state, {id, content}) {
  if (!canSend(state, content)) return state;
  return {
    ...state,
    phase: 'STREAMING',
    error: null,
    activeAssistantId: `pending-${id}`,
    messages: [
      ...state.messages,
      {id, role: 'USER', content: content.trim(), status: MESSAGE_STATUS.COMPLETED},
      {id: `pending-${id}`, role: 'ASSISTANT', content: '', status: MESSAGE_STATUS.STREAMING}
    ]
  };
}

export function applyStreamEvent(state, event) {
  const data = event?.data ?? {};
  if (event?.type === 'message.started') {
    return replaceActive(state, message => ({...message, id: data.messageId ?? message.id}));
  }
  if (event?.type === 'agent.status') {
    return {...state, agentStatus: {status: data.status, label: data.label}};
  }
  if (event?.type === 'message.delta') {
    return replaceActive(state, message => ({
      ...message,
      content: message.content + (data.content ?? '')
    }));
  }
  if (event?.type === 'message.completed') {
    const completed = replaceActive(state, message => ({
      ...message,
      status: MESSAGE_STATUS.COMPLETED
    }));
    return {
      ...completed,
      conversationId: data.conversationId ?? state.conversationId,
      phase: 'READY',
      activeAssistantId: null,
      agentStatus: {status: 'COMPLETED', label: '已完成'}
    };
  }
  if (event?.type === 'message.failed') {
    const cancelled = data.code === 'CANCELLED';
    const failed = replaceActive(state, message => ({
      ...message,
      status: cancelled ? MESSAGE_STATUS.CANCELLED : MESSAGE_STATUS.FAILED,
      error: data.message ?? '请求处理失败'
    }));
    return {
      ...failed,
      phase: cancelled ? 'READY' : 'ERROR',
      activeAssistantId: null,
      agentStatus: null,
      error: data.message ?? '请求处理失败'
    };
  }
  return state;
}

export function switchConversation(state, conversationId, messages) {
  const normalized = (messages ?? []).map(message => ({
    ...message,
    role: message.role?.toUpperCase() ?? 'ASSISTANT',
    status: message.status ?? MESSAGE_STATUS.COMPLETED
  }));
  return {
    ...state,
    conversationId: String(conversationId),
    messages: normalized,
    attachments: [],
    phase: normalized.length ? 'READY' : 'EMPTY',
    activeAssistantId: null,
    agentStatus: null,
    error: null
  };
}

function replaceActive(state, update) {
  const index = state.messages.findLastIndex(message =>
    message.role === 'ASSISTANT' && message.status === MESSAGE_STATUS.STREAMING);
  if (index < 0) return state;
  const messages = [...state.messages];
  messages[index] = update(messages[index]);
  return {...state, messages, activeAssistantId: messages[index].id};
}
