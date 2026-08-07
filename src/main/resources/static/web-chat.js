import {
  applyStreamEvent,
  beginSend,
  createInitialState,
  hasUnreadyPendingImage,
  readyAttachmentIds,
  setAttachments,
  switchConversation
} from './web-chat-state.js';

const USER_KEY = 'web-user-id';
const CONVERSATION_KEY = 'web-conversation-id';
const userId = localStorage.getItem(USER_KEY) || crypto.randomUUID();
localStorage.setItem(USER_KEY, userId);

// 登录状态管理
let isLoggedIn = false;

// 检查用户是否已登录
async function checkLoginStatus() {
  try {
    const response = await fetch('/api/web/usage', {
      credentials: 'same-origin',
      headers: {
        'X-Web-User-Id': userId
      }
    });

    if (!response.ok) {
      isLoggedIn = false;
      return false;
    }

    const usage = await response.json();
    isLoggedIn = usage.mode === 'USER';
    return isLoggedIn;
  } catch (error) {
    isLoggedIn = false;
    return false;
  }
}

// 显示登录弹窗
function showLoginModal() {
  const modal = document.getElementById('loginModal');
  if (modal) {
    modal.hidden = false;
    document.getElementById('modalUsername')?.focus();
  }
}

// 隐藏登录弹窗
function hideLoginModal() {
  const modal = document.getElementById('loginModal');
  if (modal) {
    modal.hidden = true;
  }
}

// 处理登录表单提交
async function handleLoginSubmit(event) {
  event.preventDefault();

  const username = document.getElementById('modalUsername')?.value;
  const password = document.getElementById('modalPassword')?.value;
  const errorEl = document.getElementById('loginModalError');

  if (!username || !password) {
    if (errorEl) {
      errorEl.textContent = '请输入账号和密码';
      errorEl.hidden = false;
    }
    return;
  }

  try {
    const formData = new URLSearchParams();
    formData.append('username', username);
    formData.append('password', password);

    await fetch('/login', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/x-www-form-urlencoded',
      },
      body: formData,
      credentials: 'same-origin',
      redirect: 'follow'
    });

    // 登录请求无论成功失败都会被重定向，需通过登录状态接口权威判定结果
    const loggedIn = await checkLoginStatus();
    if (loggedIn) {
      // 登录成功，隐藏弹窗并刷新页面状态
      hideLoginModal();
      // 重新加载使用量和登录状态显示
      await loadUsage();
      // 显示成功提示
      elements.usageLabel.textContent = '已登录';
      updateLoginLink(true);
    } else {
      if (errorEl) {
        errorEl.textContent = '账号或密码错误，请重新输入';
        errorEl.hidden = false;
      }
    }
  } catch (error) {
    if (errorEl) {
      errorEl.textContent = '登录失败，请稍后重试';
      errorEl.hidden = false;
    }
  }
}

// 初始化登录弹窗
function initLoginModal() {
  const modal = document.getElementById('loginModal');
  const closeBtn = document.getElementById('closeLoginModal');
  const form = document.getElementById('loginModalForm');
  const loginLink = document.getElementById('loginLink');

  if (closeBtn) {
    closeBtn.addEventListener('click', hideLoginModal);
  }

  if (modal) {
    modal.querySelector('.login-modal-backdrop')?.addEventListener('click', hideLoginModal);
  }

  if (form) {
    form.addEventListener('submit', handleLoginSubmit);
  }

  // 绑定左下角登录/退出链接
  if (loginLink) {
    // 立即设置 href为 #，避免页面跳转
    loginLink.href = '#';

    loginLink.addEventListener('click', async (event) => {
      event.preventDefault();
      event.stopPropagation();
      if (loginLink.dataset.state === 'logout') {
        // 已登录状态：执行退出登录
        await handleLogout();
      } else {
        // 未登录状态：显示登录弹窗
        showLoginModal();
      }
    });
  }
}

// 处理退出登录
async function handleLogout() {
  try {
    const response = await fetch('/logout', {
      method: 'POST',
      credentials: 'same-origin',
      headers: {
        'X-Web-User-Id': userId
      }
    });

    // 无论后端返回什么，都更新前端状态
    isLoggedIn = false;
    updateLoginLink(false);
    elements.usageLabel.textContent = '请先登录';

    // 清除会话状态
    clearUserSession();

    // 显示退出成功提示
    showToast('你已安全退出', 'success');
  } catch (error) {
    console.error('Logout failed:', error);
    // 即使请求失败，也更新前端状态
    isLoggedIn = false;
    updateLoginLink(false);
    elements.usageLabel.textContent = '请先登录';

    // 清除会话状态
    clearUserSession();

    showToast('你已安全退出', 'success');
  }
}

// 清除用户会话状态
function clearUserSession() {
  // 清空会话列表
  conversations = [];

  // 清除 localStorage 中的会话 ID
  localStorage.removeItem(CONVERSATION_KEY);

  // 清空当前会话的消息区域
  state.conversationId = null;
  state.phase = 'IDLE';
  state.messages = [];

  // 清空消息显示
  if (elements.messages) {
    elements.messages.innerHTML = '';
  }

  // 显示欢迎面板
  if (elements.welcomePanel) {
    elements.welcomePanel.hidden = false;
  }

  // 重置当前会话标题
  if (elements.currentConversationTitle) {
    elements.currentConversationTitle.textContent = '新的对话';
  }

  // 重新渲染会话列表
  renderConversationList();

  // 重新渲染页面
  render();
}

// 显示提示消息
function showToast(message, type = 'info') {
  // 移除已有的提示
  const existingToast = document.querySelector('.toast-message');
  if (existingToast) {
    existingToast.remove();
  }

  // 创建提示元素
  const toast = document.createElement('div');
  toast.className = `toast-message toast-${type}`;
  toast.textContent = message;
  toast.style.cssText = `
    position: fixed;
    top: 20px;
    left: 50%;
    transform: translateX(-50%);
    padding: 12px 24px;
    border-radius: 8px;
    color: white;
    font-size: 14px;
    font-weight: 500;
    z-index: 10000;
    animation: fadeInOut 3s ease-in-out;
    background-color: ${type === 'success' ? '#10b981' : type === 'error' ? '#ef4444' : '#3b82f6'};
  `;

  document.body.appendChild(toast);

  // 3秒后自动移除
  setTimeout(() => {
    toast.remove();
  }, 3000);
}

const elements = Object.fromEntries([
  'appShell', 'conversationList', 'conversationCount', 'conversationSearch',
  'newConversation', 'currentConversationTitle', 'welcomePanel', 'messages',
  'messageScroll', 'chatForm', 'messageInput', 'sendButton', 'stopButton',
  'errorBanner', 'connectionBadge', 'toggleContext', 'closeContext', 'scrim',
  'openConversations', 'traceList', 'traceState', 'usageLabel', 'attachButton',
  'fileInput', 'attachmentList', 'fileCount', 'contextCount', 'backToBottom',
  'imagePreviewBar'
].map(id => [id, document.getElementById(id)]));

let state = createInitialState();
let conversations = [];
let activeRequest = null;
// 滚动贴底标记：发送消息或打开会话时置为 true，渲染后消费；流式期间始终贴底
let scrollPinned = true;
// 待发送图片：{id, fileName, objectUrl, status}，粘贴/选择图片后先上传，发送时并入 attachmentIds
let pendingImages = [];
// 已随消息发送过的图片 id：不再重复注入后续消息上下文，也不在右侧文件面板重复展示
let sentImageIds = new Set();
const MAX_PENDING_IMAGES = 4;

async function initialize() {
  bindInteractions();
  initLoginModal();
  autoResize();

  // 检查登录状态
  await checkLoginStatus();

  await Promise.all([loadUsage(), loadConversations(), loadQuickTasks()]);
  const requested = new URLSearchParams(location.search).get('conversationId')
    || localStorage.getItem(CONVERSATION_KEY);
  if (requested && conversations.some(item => String(item.id) === String(requested))) {
    await openConversation(String(requested));
  } else {
    render();
  }
}

function bindInteractions() {
  elements.chatForm.addEventListener('submit', event => {
    event.preventDefault();
    sendMessage(elements.messageInput.value);
  });
  elements.messageInput.addEventListener('keydown', event => {
    if (event.key === 'Enter' && !event.shiftKey && !event.isComposing) {
      event.preventDefault();
      sendMessage(elements.messageInput.value);
    }
  });
  elements.messageInput.addEventListener('input', () => {
    autoResize();
    updateSendButton();
  });
  elements.newConversation.addEventListener('click', startNewConversation);
  elements.conversationSearch.addEventListener('input', renderConversationList);
  elements.stopButton.addEventListener('click', stopGeneration);
  elements.toggleContext.addEventListener('click', () => setPanel('right', true));
  elements.closeContext.addEventListener('click', () => setPanel('right', false));
  elements.openConversations?.addEventListener('click', () => setPanel('left', true));
  elements.scrim.addEventListener('click', closePanels);
  document.querySelectorAll('[data-close="left"]').forEach(button =>
    button.addEventListener('click', () => setPanel('left', false)));
  document.querySelectorAll('[data-prompt]').forEach(button =>
    button.addEventListener('click', () => usePrompt(button.dataset.prompt)));
  elements.attachButton.addEventListener('click', () => elements.fileInput.click());
  elements.fileInput.addEventListener('change', uploadSelectedFiles);
  // 粘贴图片：从剪贴板提取图片文件，立即上传并显示预览
  elements.messageInput.addEventListener('paste', handlePasteImage);
  elements.messageScroll.addEventListener('scroll', updateBackToBottom);
  elements.backToBottom?.addEventListener('click', () => {
    scrollMessagesToBottom('smooth');
    elements.backToBottom.hidden = true;
  });
}

async function loadUsage() {
  try {
    const response = await api('/api/web/usage');
    if (!response.ok) return;
    const usage = await response.json();
    isLoggedIn = usage.mode === 'USER';
    // 未登录时仅提示需要登录，不再展示匿名剩余次数
    elements.usageLabel.textContent = usage.mode === 'USER'
      ? '已登录' : '请先登录';
    updateLoginLink(usage.mode === 'USER');
    if (usage.loginRequired) {
      elements.usageLabel.innerHTML = '额度已用完 <a href="/login" class="login-trigger">登录</a>';
      // 重新绑定登录链接
      document.querySelectorAll('.login-trigger').forEach(link => {
        link.addEventListener('click', (event) => {
          event.preventDefault();
          showLoginModal();
        });
      });
    }
  } catch (_) {
    elements.usageLabel.textContent = '请先登录';
  }
}

// 根据登录状态切换左下角链接：未登录显示"登录"（点击弹窗），已登录显示"退出登录"（点击退出）
function updateLoginLink(loggedIn) {
  const loginLink = document.getElementById('loginLink');
  if (!loginLink) return;
  if (loggedIn) {
    loginLink.textContent = '退出登录';
    loginLink.href = '#';
    loginLink.dataset.state = 'logout';
  } else {
    loginLink.textContent = '登录';
    loginLink.href = '#';
    loginLink.dataset.state = 'login';
  }
}

async function loadQuickTasks() {
  try {
    const response = await api('/api/web/quick-tasks/featured');
    if (!response.ok) return;
    const tasks = await response.json();
    if (!tasks.length) return;
    const grid = document.querySelector('.quick-grid');
    if (!grid) return;
    grid.replaceChildren(...tasks.map(task => {
      const button = document.createElement('button');
      button.type = 'button';
      button.dataset.prompt = task.prompt;
      button.textContent = task.title;
      button.addEventListener('click', () => usePrompt(button.dataset.prompt));
      return button;
    }));
  } catch (_) {
    // 保留 HTML 中的默认快捷任务
  }
}

async function loadConversations() {
  try {
    const response = await api('/api/web/conversations?size=100');
    if (!response.ok) throw new Error('会话列表加载失败');
    const body = await response.json();
    conversations = body.items ?? [];
    renderConversationList();
  } catch (error) {
    showError(error.message);
  }
}

async function createConversation(title = '新会话') {
  const response = await api('/api/web/conversations', {
    method: 'POST',
    headers: {'Content-Type': 'application/json'},
    body: JSON.stringify({title})
  });
  if (!response.ok) throw new Error('新会话创建失败');
  const created = await response.json();
  conversations.unshift(created);
  renderConversationList();
  return String(created.id);
}

async function openConversation(id) {
  if (state.phase === 'STREAMING') return;
  setConnection('busy', '加载中');
  try {
    const response = await api(`/api/web/conversations/${encodeURIComponent(id)}/messages`);
    if (!response.ok) throw new Error('历史消息加载失败');
    const body = await response.json();
    state = switchConversation(state, id, body.items ?? []);
    clearPendingImages();
    await loadAttachments();
    localStorage.setItem(CONVERSATION_KEY, id);
    history.replaceState(null, '', `/web-chat?conversationId=${encodeURIComponent(id)}`);
    setPanel('left', false);
    scrollPinned = true;
    render();
    setConnection('ready', '已就绪');
  } catch (error) {
    setConnection('error', '加载失败');
    showError(error.message);
  }
}

function startNewConversation() {
  if (state.phase === 'STREAMING') return;
  state = createInitialState();
  localStorage.removeItem(CONVERSATION_KEY);
  history.replaceState(null, '', '/web-chat');
  elements.messageInput.value = '';
  clearPendingImages();
  setPanel('left', false);
  render();
  elements.messageInput.focus();
}

async function uploadSelectedFiles() {
  const files = [...elements.fileInput.files];
  elements.fileInput.value = '';
  if (!files.length) return;
  hideError();
  try {
    if (!state.conversationId) {
      state = {...state, conversationId: await createConversation('文件分析')};
      localStorage.setItem(CONVERSATION_KEY, state.conversationId);
      history.replaceState(null, '', `/web-chat?conversationId=${state.conversationId}`);
    }
    setPanel('right', true);
    for (const file of files) {
      if (file.type.startsWith('image/') && pendingImages.length >= MAX_PENDING_IMAGES) {
        showError(`最多同时发送 ${MAX_PENDING_IMAGES} 张图片`);
        break;
      }
      const response = await uploadFile(file);
      if (!response.ok) throw new Error(await responseMessage(response, '文件上传失败'));
      if (file.type.startsWith('image/')) {
        addPendingImage(await response.json(), file);
      } else {
        state = setAttachments(state, [...state.attachments, await response.json()]);
        renderAttachments();
      }
    }
    await pollAttachments();
  } catch (error) {
    showError(error.message);
  }
}

// 从剪贴板粘贴图片：Ctrl+V 后自动上传并预览
async function handlePasteImage(event) {
  const items = event.clipboardData?.items;
  if (!items) return;
  const imageItem = [...items].find(item => item.kind === 'file' && item.type.startsWith('image/'));
  if (!imageItem) return;
  const file = imageItem.getAsFile();
  if (!file) return;
  event.preventDefault();
  if (pendingImages.length >= MAX_PENDING_IMAGES) {
    showError(`最多同时发送 ${MAX_PENDING_IMAGES} 张图片`);
    return;
  }
  hideError();
  try {
    const conversationId = await ensureConversation('图片');
    const response = await uploadFile(file);
    if (!response.ok) throw new Error(await responseMessage(response, '图片上传失败'));
    addPendingImage(await response.json(), file, conversationId);
  } catch (error) {
    showError(error.message);
  }
}

// 确保存在会话，返回 conversationId
async function ensureConversation(title = '新会话') {
  if (state.conversationId) return state.conversationId;
  const id = await createConversation(title);
  state = {...state, conversationId: id};
  localStorage.setItem(CONVERSATION_KEY, id);
  history.replaceState(null, '', `/web-chat?conversationId=${encodeURIComponent(id)}`);
  return id;
}

async function uploadFile(file) {
  const form = new FormData();
  form.append('file', file);
  return api(attachmentUrl(), {method: 'POST', body: form});
}

// 将图片加入待发送预览条（粘贴即上传，附件记录同时进入右侧文件面板）
function addPendingImage(attachment, file) {
  const objectUrl = URL.createObjectURL(file);
  pendingImages = [...pendingImages, {
    id: attachment.id,
    fileName: attachment.fileName,
    objectUrl,
    status: attachment.status
  }];
  state = setAttachments(state, [...state.attachments, attachment]);
  renderAttachments();
  renderImagePreview();
  // 新增待发送图片：立即启动后台轮询，避免 20s 后放弃导致 UI 卡在"解析中"
  scheduleAttachmentPoll();
}

// 渲染输入框上方的图片预览条（类似 DeepSeek：缩略图 + 删除按钮；解析中显示蒙层 + 顺时针填充圆环）
function renderImagePreview() {
  const bar = elements.imagePreviewBar;
  if (!bar) return;
  if (!pendingImages.length) {
    bar.hidden = true;
    bar.replaceChildren();
    elements.chatForm.classList.remove('composer-with-images');
    updateSendButton();
    return;
  }
  bar.hidden = false;
  elements.chatForm.classList.add('composer-with-images');
  bar.replaceChildren(...pendingImages.map(image => {
    const wrap = document.createElement('div');
    wrap.className = 'image-preview';
    const img = document.createElement('img');
    img.src = image.objectUrl;
    img.alt = image.fileName;
    const remove = document.createElement('button');
    remove.className = 'image-remove';
    remove.type = 'button';
    remove.textContent = '×';
    remove.title = '移除图片';
    remove.addEventListener('click', () => removePendingImage(image.id));
    wrap.append(img, remove);
    if (image.status !== 'READY') {
      // 未就绪：叠加蒙层与顺时针扫描的圆环；视觉上表达"正在解析"
      wrap.classList.add('is-processing');
      wrap.insertAdjacentHTML('beforeend',
        '<svg class="image-progress" viewBox="0 0 36 36" aria-hidden="true">'
        + '<circle class="track" cx="18" cy="18" r="15"></circle>'
        + '<circle class="arc" cx="18" cy="18" r="15"></circle>'
        + '</svg>');
      const status = document.createElement('span');
      status.className = 'image-status';
      status.textContent = image.status === 'UPLOADING' ? '上传中' : '解析中';
      wrap.append(status);
    } else if (image.status === 'FAILED') {
      // 解析失败：只展示失败状态文案，不上蒙层，让用户看到原图决定是否重传
      const status = document.createElement('span');
      status.className = 'image-status';
      status.style.background = 'rgba(220, 76, 94, .7)';
      status.textContent = '解析失败';
      wrap.append(status);
    }
    return wrap;
  }));
  // 预览条变化会改变发送按钮的可用性：图片就绪/移除/新增后及时同步
  updateSendButton();
}

// 删除待发送图片：调用删除接口并移除预览
async function removePendingImage(attachmentId) {
  const image = pendingImages.find(value => value.id === attachmentId);
  if (image) URL.revokeObjectURL(image.objectUrl);
  pendingImages = pendingImages.filter(value => value.id !== attachmentId);
  renderImagePreview();
  try {
    const response = await api(`${attachmentUrl()}/${attachmentId}`, {method: 'DELETE'});
    if (!response.ok) showError(await responseMessage(response, '图片删除失败'));
  } catch (_) {
    // 本地已移除，接口失败仅提示，不阻断
  }
  state = setAttachments(state, state.attachments.filter(file => file.id !== attachmentId));
  renderAttachments();
}

async function loadAttachments() {
  if (!state.conversationId) {
    state = setAttachments(state, []);
    renderAttachments();
    return;
  }
  const response = await api(attachmentUrl());
  if (response.status === 401) {
    state = setAttachments(state, []);
    renderAttachments();
    return;
  }
  if (!response.ok) throw new Error(await responseMessage(response, '文件列表加载失败'));
  state = setAttachments(state, (await response.json())
    .filter(file => !sentImageIds.has(file.id)));
  syncPendingImageStatus();
  renderAttachments();
  // 拉取后只要还有未就绪图片，就持续轮询；全部就绪时 scheduleAttachmentPoll 内部自动停止
  scheduleAttachmentPoll();
}

// 将待发送图片的解析状态与右侧附件列表对齐（UPLOADING → PROCESSING → READY）
function syncPendingImageStatus() {
  let changed = false;
  pendingImages = pendingImages.map(image => {
    const server = state.attachments.find(file => file.id === image.id);
    if (server && server.status !== image.status) {
      changed = true;
      return {...image, status: server.status};
    }
    return image;
  });
  if (changed) renderImagePreview();
}

async function pollAttachments() {
  // 兼容旧调用：内部委托给后台持续轮询，不再有 20 次上限
  scheduleAttachmentPoll();
}

// 解析期间持续轮询附件状态，直到全部就绪后自动停止。
// 旧实现固定 20 次（≈20s）就放弃，导致解析超过 20s 时 UI 一直停留在"解析中"。
// 这里改为：只要仍有 UPLOADING/PROCESSING 状态的图片，就每 2.5s 拉一次；
// 全部 READY/FAILED 后自动停轮，不浪费请求。
let attachmentPollHandle = null;
function scheduleAttachmentPoll() {
  if (attachmentPollHandle) return;
  const tick = async (initial) => {
    attachmentPollHandle = null;
    try {
      await loadAttachments();
    } catch (_) {
      // 单次拉取失败不阻塞，下次继续
    }
    if (state.attachments.some(file => ['UPLOADING', 'PROCESSING'].includes(file.status))) {
      // 第一次 1s 后就回访，给用户较快的"已收到"反馈；之后每 2.5s 拉一次
      attachmentPollHandle = setTimeout(() => tick(false), initial ? 1000 : 2500);
    }
  };
  attachmentPollHandle = setTimeout(() => tick(true), 500);
}

async function deleteAttachment(attachment) {
  const response = await api(`${attachmentUrl()}/${attachment.id}`, {method: 'DELETE'});
  if (!response.ok) return showError(await responseMessage(response, '文件删除失败'));
  state = setAttachments(state, state.attachments.filter(file => file.id !== attachment.id));
  renderAttachments();
}

function attachmentUrl() {
  return `/api/web/conversations/${encodeURIComponent(state.conversationId)}/attachments`;
}

async function sendMessage(raw) {
  const text = raw?.trim() ?? '';
  const hasImages = pendingImages.length > 0;
  if (state.phase === 'STREAMING') return;
  if (!text && !hasImages) return;

  // 检查登录状态
  console.log('Checking login status before sending message...');
  const loggedIn = await checkLoginStatus();
  console.log('Login status:', loggedIn, 'isLoggedIn:', isLoggedIn);
  if (!loggedIn) {
    console.log('User not logged in, showing login modal');
    showLoginModal();

    // 显示提示信息
    showError('请先登录后再聊天');

    // 3秒后自动隐藏提示
    setTimeout(() => {
      hideError();
    }, 3000);

    return;
  }

  hideError();
  try {
    const conversationId = await ensureConversation(
      text ? text.replace(/\s+/g, ' ').slice(0, 28) : '图片');
    state = {...state, conversationId};
    // 图片需解析完成后才能随消息发送
    const imageIds = await waitForImagesReady();
    const imageIdSet = new Set(imageIds);
    // 文档附件（非本次图片）继续作为会话上下文携带
    const documentIds = readyAttachmentIds(state).filter(id => !imageIdSet.has(id));
    const clientMessageId = crypto.randomUUID();
    const displayContent = text || `[图片${imageIds.length ? ` ×${imageIds.length}` : ''}]`;
    state = beginSend(state, {id: clientMessageId, content: displayContent});
    elements.messageInput.value = '';
    autoResize();
    clearPendingImages();
    scrollPinned = true;
    render();
    setConnection('busy', '处理中');
    activeRequest = new AbortController();
    const response = await api('/api/web/chat', {
      method: 'POST',
      headers: {'Content-Type': 'application/json', Accept: 'text/event-stream'},
      body: JSON.stringify({
        message: text,
        conversationId: state.conversationId,
        userId,
        attachmentIds: [...documentIds, ...imageIds],
        clientMessageId
      }),
      signal: activeRequest.signal
    });
    if (!response.ok || !response.body) {
      if (response.status === 403) {
        const body = await response.json().catch(() => ({}));
        if (body.errorCode === 'USAGE_EXCEEDED') {
          elements.usageLabel.innerHTML = '额度已用完 <a href="/login" class="login-trigger">登录</a>';
          document.querySelectorAll('.login-trigger').forEach(link => {
            link.addEventListener('click', (event) => {
              event.preventDefault();
              showLoginModal();
            });
          });
          throw new Error(body.message || '匿名额度已用完，请登录后继续使用');
        }
      }
      throw new Error('无法建立流式连接');
    }
    await consumeSse(response.body);
    // 发送成功：图片标记为已使用，不再随后续消息重复注入上下文
    if (imageIds.length) markImagesSent(imageIds);
    await Promise.all([loadConversations(), loadUsage()]);
  } catch (error) {
    if (error.name === 'AbortError') return;
    const recovered = await recoverAfterDisconnect();
    if (!recovered) {
      state = applyStreamEvent(state, {
        type: 'message.failed',
        data: {code: 'NETWORK_ERROR', message: '连接中断，请重试'}
      });
      setConnection('error', '连接中断');
      render();
    }
  } finally {
    activeRequest = null;
    render();
  }
}

// 等待所有待发送图片解析完成（最多 30 秒），返回 attachmentId 列表
async function waitForImagesReady() {
  const ids = pendingImages.map(image => String(image.id));
  for (let attempt = 0; attempt < 30; attempt += 1) {
    const pending = pendingImages.filter(image =>
      !['READY', 'FAILED'].includes(image.status));
    if (!pending.length) break;
    await wait(1000);
    await loadAttachments().catch(() => {});
  }
  return pendingImages
    .filter(image => image.status === 'READY')
    .map(image => String(image.id));
}

// 清空预览条并释放本地预览 URL（不标记已发送，用于切换会话/新建会话时的 UI 清理）
function clearPendingImages() {
  pendingImages.forEach(image => URL.revokeObjectURL(image.objectUrl));
  pendingImages = [];
  renderImagePreview();
}

// 发送成功后标记图片已使用：不再注入后续上下文，并从右侧文件面板移除
function markImagesSent(imageIds) {
  imageIds.forEach(id => sentImageIds.add(id));
  state = setAttachments(state, state.attachments.filter(
    file => !sentImageIds.has(file.id)));
  renderAttachments();
}

async function consumeSse(stream) {
  const reader = stream.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  while (true) {
    const {value, done} = await reader.read();
    buffer += decoder.decode(value ?? new Uint8Array(), {stream: !done});
    const parts = buffer.split(/\r?\n\r?\n/);
    buffer = parts.pop() ?? '';
    for (const block of parts) handleSseBlock(block);
    if (done) break;
  }
  if (buffer.trim()) handleSseBlock(buffer);
}

function handleSseBlock(block) {
  let type = 'message';
  const dataLines = [];
  for (const line of block.split(/\r?\n/)) {
    if (line.startsWith('event:')) type = line.slice(6).trim();
    if (line.startsWith('data:')) dataLines.push(line.slice(5).trim());
  }
  if (!dataLines.length) return;
  const data = JSON.parse(dataLines.join('\n'));
  state = applyStreamEvent(state, {type, data});
  render();
}

async function recoverAfterDisconnect() {
  if (!state.conversationId) return false;
  for (const delay of [400, 900]) {
    await wait(delay);
    try {
      const response = await api(`/api/web/conversations/${state.conversationId}/messages`);
      if (!response.ok) continue;
      const body = await response.json();
      const latest = body.items?.at(-1);
      if (latest?.role === 'ASSISTANT') {
        state = switchConversation(state, state.conversationId, body.items);
        setConnection('ready', '已恢复');
        render();
        return true;
      }
    } catch (_) {
      continue;
    }
  }
  return false;
}

function stopGeneration() {
  activeRequest?.abort();
  state = applyStreamEvent(state, {
    type: 'message.failed', data: {code: 'CANCELLED', message: '已停止生成'}
  });
  setConnection('ready', '已停止');
  render();
}

function render() {
  const hasMessages = state.messages.length > 0;
  elements.welcomePanel.hidden = hasMessages;
  elements.messages.hidden = !hasMessages;
  elements.messages.replaceChildren(...state.messages.map(renderMessage));
  elements.stopButton.hidden = state.phase !== 'STREAMING';
  elements.sendButton.hidden = state.phase === 'STREAMING';
  updateSendButton();
  elements.currentConversationTitle.textContent = currentConversation()?.title ?? '新的对话';
  renderTrace();
  renderAttachments();
  renderConversationList();
  if (state.error) showError(state.error);
  requestAnimationFrame(() => {
    // 流式期间始终跟随最新输出（用户上滚不暂停）；非流式仅在明确贴底时滚动一次，
    // 回答结束后不再强制滚动，用户可以自由上滚阅读
    if (state.phase === 'STREAMING' || scrollPinned) {
      scrollMessagesToBottom('instant');
      scrollPinned = false;
    }
    updateBackToBottom();
  });
}

// 将消息区滚动到底部；behavior 传 'instant' 避免流式期间平滑滚动造成滞后
function scrollMessagesToBottom(behavior = 'instant') {
  elements.messageScroll.scrollTo({top: elements.messageScroll.scrollHeight, behavior});
}

// 距离底部较远且不在流式输出时，显示"回到底部"悬浮按钮
function updateBackToBottom() {
  if (!elements.backToBottom) return;
  const el = elements.messageScroll;
  const distance = el.scrollHeight - el.scrollTop - el.clientHeight;
  elements.backToBottom.hidden = distance < 240 || state.phase === 'STREAMING';
}

function renderAttachments() {
  const files = state.attachments ?? [];
  const readyCount = readyAttachmentIds(state).length;
  elements.fileCount.textContent = String(files.length);
  elements.contextCount.textContent = String(readyCount);
  if (!files.length) {
    elements.attachmentList.className = 'empty-context';
    elements.attachmentList.innerHTML = '<div aria-hidden="true">◎</div><p>这个会话还没有文件</p><small>登录后可以上传 PDF、Word、TXT 和 Markdown</small>';
    return;
  }
  elements.attachmentList.className = 'attachment-list';
  elements.attachmentList.replaceChildren(...files.map(file => {
    const row = document.createElement('div');
    row.className = `attachment-row ${file.status.toLowerCase()}`;
    const detail = document.createElement('div');
    const name = document.createElement('strong');
    name.textContent = file.fileName;
    const status = document.createElement('small');
    status.textContent = attachmentStatus(file);
    detail.append(name, status);
    const remove = actionButton('×', () => deleteAttachment(file), `删除 ${file.fileName}`);
    remove.disabled = ['UPLOADING', 'PROCESSING'].includes(file.status);
    row.append(detail, remove);
    return row;
  }));
}

function attachmentStatus(file) {
  if (file.status === 'READY') return `${formatBytes(file.size)} · 已加入上下文`;
  if (file.status === 'UPLOADING') return '正在上传';
  if (file.status === 'PROCESSING') return '正在解析';
  return file.errorMessage || '解析失败';
}

function formatBytes(value) {
  if (value < 1024) return `${value} B`;
  if (value < 1024 * 1024) return `${Math.ceil(value / 1024)} KB`;
  return `${(value / 1024 / 1024).toFixed(1)} MB`;
}

function renderMessage(message) {
  const article = document.createElement('article');
  article.className = `message ${message.role.toLowerCase()}`;
  article.dataset.messageId = message.id;
  if (message.role === 'USER') {
    const body = document.createElement('div');
    body.className = 'message-body';
    body.textContent = message.content;
    article.append(body);
    return article;
  }
  const avatar = document.createElement('div');
  avatar.className = 'avatar';
  avatar.textContent = 'AI';
  const body = document.createElement('div');
  body.className = 'message-body';
  if (message.status === 'STREAMING' && !message.content) {
    const typing = document.createElement('div');
    typing.className = 'typing';
    typing.innerHTML = '<i></i><i></i><i></i>';
    body.append(typing);
  } else {
    const content = document.createElement('div');
    content.className = 'rich-text';
    renderRichText(content, message.content || '');
    body.append(content);
  }
  if (message.error) {
    const error = document.createElement('p');
    error.className = 'message-error';
    error.textContent = message.error;
    body.append(error);
  }
  const meta = document.createElement('div');
  meta.className = 'message-meta';
  meta.textContent = statusLabel(message.status);
  if (message.content) meta.append(actionButton('复制', () => navigator.clipboard.writeText(message.content)));
  if (message.status === 'FAILED') meta.append(actionButton('重试', retryLastMessage));
  body.append(meta);
  article.append(avatar, body);
  return article;
}

function renderRichText(container, text) {
  if (!text) return;
  // marked 将 Markdown 解析为 HTML，DOMPurify 消毒后注入，防止 XSS
  if (window.marked && window.DOMPurify) {
    const html = window.marked.parse(text, {gfm: true, breaks: true});
    container.innerHTML = window.DOMPurify.sanitize(html);
    container.querySelectorAll('a').forEach(link => {
      link.target = '_blank';
      link.rel = 'noopener noreferrer';
    });
    container.querySelectorAll('pre').forEach(enhanceCodeBlock);
    return;
  }
  // 兜底：库加载失败时按纯文本展示
  const p = document.createElement('p');
  p.textContent = text;
  container.append(p);
}

// 为 marked 生成的代码块补充语言标签和复制按钮
function enhanceCodeBlock(pre) {
  const code = pre.querySelector('code');
  if (!code) return;
  const langMatch = /language-(\S+)/.exec(code.className);
  const header = document.createElement('div');
  header.className = 'code-header';
  const langSpan = document.createElement('span');
  langSpan.textContent = langMatch?.[1] ?? 'code';
  const copyBtn = document.createElement('button');
  copyBtn.textContent = '复制';
  copyBtn.addEventListener('click', () => {
    navigator.clipboard.writeText(code.textContent).then(() => {
      copyBtn.textContent = '已复制';
      setTimeout(() => copyBtn.textContent = '复制', 2000);
    });
  });
  header.append(langSpan, copyBtn);
  pre.prepend(header);
}

function renderTrace() {
  const order = ['UNDERSTANDING', 'PROCESSING', 'COMPLETED'];
  const current = state.agentStatus?.status;
  const currentIndex = order.indexOf(current);
  elements.traceList.querySelectorAll('li').forEach((item, index) => {
    item.classList.toggle('active', index === currentIndex);
    item.classList.toggle('done', current === 'COMPLETED' || (currentIndex > index));
  });
  elements.traceState.textContent = state.agentStatus?.label ?? '等待任务';
}

function renderConversationList() {
  const keyword = elements.conversationSearch.value.trim().toLowerCase();
  const visible = conversations.filter(item => item.title.toLowerCase().includes(keyword));
  elements.conversationCount.textContent = String(conversations.length);
  if (!visible.length) {
    const empty = document.createElement('p');
    empty.className = 'empty-list';
    empty.textContent = keyword ? '没有匹配的会话' : '发送第一条消息后，会话会出现在这里';
    elements.conversationList.replaceChildren(empty);
    return;
  }
  elements.conversationList.replaceChildren(...visible.map(item => {
    const row = document.createElement('div');
    row.className = `conversation-item ${String(item.id) === state.conversationId ? 'active' : ''}`;
    const open = document.createElement('button');
    open.className = 'conversation-open';
    open.innerHTML = `<strong></strong><small></small>`;
    open.querySelector('strong').textContent = item.title;
    open.querySelector('small').textContent = formatTime(item.updatedAt || item.createdAt);
    open.addEventListener('click', () => openConversation(String(item.id)));
    const actions = document.createElement('div');
    actions.className = 'conversation-actions';
    actions.append(actionButton('✎', () => renameConversation(item), '重命名会话'));
    actions.append(actionButton('×', () => deleteConversation(item), '删除会话'));
    row.append(open, actions);
    return row;
  }));
}

async function renameConversation(item) {
  const title = prompt('输入新的会话名称', item.title)?.trim();
  if (!title || title === item.title) return;
  const response = await api(`/api/web/conversations/${item.id}`, {
    method: 'PATCH', headers: {'Content-Type': 'application/json'}, body: JSON.stringify({title})
  });
  if (!response.ok) return showError('会话重命名失败');
  Object.assign(item, await response.json());
  render();
}

async function deleteConversation(item) {
  if (!confirm(`删除会话“${item.title}”？`)) return;
  const response = await api(`/api/web/conversations/${item.id}`, {method: 'DELETE'});
  if (!response.ok) return showError('会话删除失败');
  conversations = conversations.filter(value => value.id !== item.id);
  if (String(item.id) === state.conversationId) startNewConversation();
  renderConversationList();
}

function usePrompt(promptText) {
  elements.messageInput.value = promptText;
  autoResize();
  setPanel('left', false);
  elements.messageInput.focus();
  updateSendButton();
}

// 发送按钮可用性：
//  - 流式期间：禁用；
//  - 输入与图片均为空：禁用；
//  - 有待发送图片仍处于解析中：切到"锁定"样式并禁用，避免半成品被发出
// 文本输入会保留在输入框，等解析完成后用户可继续点击发送
function updateSendButton() {
  const hasInput = Boolean(elements.messageInput.value.trim());
  const hasImages = pendingImages.length > 0;
  const isStreaming = state.phase === 'STREAMING';
  const parsing = hasUnreadyPendingImage(pendingImages);
  // 解析中：按钮进入"锁定"外观（浅蓝色），仍可看见但不可点击
  const lockForParsing = parsing;
  elements.sendButton.classList.toggle('is-locked', lockForParsing);
  elements.sendButton.disabled = isStreaming || (!hasInput && !hasImages) || lockForParsing;
}

function retryLastMessage() {
  const previous = [...state.messages].reverse().find(message => message.role === 'USER');
  if (previous) sendMessage(previous.content);
}

function actionButton(label, action, title = label) {
  const button = document.createElement('button');
  button.className = 'message-action';
  button.type = 'button';
  button.textContent = label;
  button.title = title;
  button.addEventListener('click', action);
  return button;
}

function setPanel(panel, open) {
  if (panel === 'left') elements.appShell.classList.toggle('left-open', open);
  if (panel === 'right') {
    elements.appShell.classList.toggle('context-open', open);
    elements.toggleContext.setAttribute('aria-expanded', String(open));
  }
}

function closePanels() {
  setPanel('left', false);
  setPanel('right', false);
}

function setConnection(mode, text) {
  elements.connectionBadge.className = `connection-badge ${mode === 'ready' ? '' : mode}`;
  elements.connectionBadge.lastChild.textContent = ` ${text}`;
}

function showError(message) {
  elements.errorBanner.textContent = message;
  elements.errorBanner.hidden = false;
}

function hideError() {
  elements.errorBanner.hidden = true;
  elements.errorBanner.textContent = '';
}

function currentConversation() {
  return conversations.find(item => String(item.id) === state.conversationId);
}

function autoResize() {
  elements.messageInput.style.height = 'auto';
  elements.messageInput.style.height = `${Math.min(elements.messageInput.scrollHeight, 160)}px`;
}

function formatTime(value) {
  if (!value) return '刚刚';
  return new Intl.DateTimeFormat('zh-CN', {month: 'numeric', day: 'numeric'}).format(new Date(value));
}

function statusLabel(status) {
  return ({STREAMING: '正在生成', COMPLETED: '已完成', FAILED: '生成失败', CANCELLED: '已停止'})[status] ?? '';
}

function api(url, options = {}) {
  const headers = new Headers(options.headers ?? {});
  headers.set('X-Web-User-Id', userId);
  return fetch(url, {...options, headers});
}

async function responseMessage(response, fallback) {
  try {
    const body = await response.json();
    return body.detail || body.message || fallback;
  } catch (_) {
    return fallback;
  }
}

function wait(milliseconds) {
  return new Promise(resolve => setTimeout(resolve, milliseconds));
}

// 确保 DOM 加载完成后再初始化
console.log('Document ready state:', document.readyState);
if (document.readyState === 'loading') {
  console.log('Adding DOMContentLoaded listener');
  document.addEventListener('DOMContentLoaded', () => {
    console.log('DOMContentLoaded fired, calling initialize');
    initialize();
  });
} else {
  // 如果 DOM 已经加载完成，直接初始化
  console.log('DOM already loaded, calling initialize immediately');
  initialize();
}
