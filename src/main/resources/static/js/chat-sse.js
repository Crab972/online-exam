/**
 * chat-sse.js — AI 助手前端逻辑（从 chat.html 提取）
 * 依赖：marked（CDN 加载）、api / getCurrentUser（app.js）
 */
;(function () {
  'use strict'

  // ===================== 全局状态 =====================
  var isFirstMessage = true
  var context = ''
  var lastQuestion = ''
  var retryCount = 0
  var historyData = []
  var currentHistoryId = null
  var openDropdownId = null
  var currentTimeoutId = null

  // ===================== 工具函数 =====================

  function escapeHtml(text) {
    if (!text) return ''
    return String(text)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;')
  }

  function formatTime(dateStr) {
    if (!dateStr) return ''
    var d = new Date(dateStr)
    if (isNaN(d.getTime())) return ''
    var hours = d.getHours().toString().padStart(2, '0')
    var mins = d.getMinutes().toString().padStart(2, '0')
    return hours + ':' + mins
  }

  function formatDate(dateStr) {
    if (!dateStr) return ''
    var d = new Date(dateStr)
    if (isNaN(d.getTime())) return ''
    var month = (d.getMonth() + 1).toString().padStart(2, '0')
    var day = d.getDate().toString().padStart(2, '0')
    var hours = d.getHours().toString().padStart(2, '0')
    var mins = d.getMinutes().toString().padStart(2, '0')
    return month + '-' + day + ' ' + hours + ':' + mins
  }

  function truncateTitle(text, maxLen) {
    if (!text) return ''
    maxLen = maxLen || 20
    return text.length > maxLen ? text.substring(0, maxLen) + '...' : text
  }

  // ===================== Markdown 渲染（marked 优先，正则降级） =====================

  function renderMarkdown(text) {
    if (!text) return ''
    if (typeof marked !== 'undefined' && typeof marked.parse === 'function') {
      try {
        return marked.parse(text)
      } catch (e) {
        console.warn('marked.parse() 异常，降级为正则渲染:', e)
      }
    }
    // 正则降级
    var t = text
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
    // 代码块
    t = t.replace(/```(\w*)\n?([\s\S]*?)```/g, function (_, lang, code) {
      return '<pre><code>' + code.trim() + '</code></pre>'
    })
    t = t.replace(/`([^`]+)`/g, '<code>$1</code>')
    t = t.replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
    t = t.replace(/^###\s*(.+)$/gm, '<h3>$1</h3>')
    t = t.replace(/^##\s*(.+)$/gm, '<h2>$1</h2>')
    t = t.replace(/^#\s*(.+)$/gm, '<h1>$1</h1>')
    var lines = t.split('\n')
    var out = []
    var inUl = false
    var inTable = false
    var tableRows = []
    for (var i = 0; i < lines.length; i++) {
      var ln = lines[i]
      if (/^\|.+\|$/.test(ln)) {
        if (!inTable) { inTable = true; tableRows = [] }
        var cells = ln.replace(/^\||\|$/g, '').split('|')
        tableRows.push(cells)
        continue
      }
      if (inTable) {
        var html = '<table>'
        for (var r = 0; r < tableRows.length; r++) {
          var isSep = /^[\-:|\s]+$/.test(tableRows[r].join(''))
          if (isSep) continue
          var tag = (r === 0) ? 'th' : 'td'
          html += '<tr>'
          for (var c = 0; c < tableRows[r].length; c++) {
            html += '<' + tag + '>' + tableRows[r][c].trim() + '</' + tag + '>'
          }
          html += '</tr>'
        }
        html += '</table>'
        out.push(html)
        inTable = false
      }
      var m = ln.match(/^[\-*]\s*(.+)$/)
      if (m) {
        if (!inUl) { out.push('<ul>'); inUl = true }
        out.push('<li>' + m[1] + '</li>')
      } else {
        if (inUl) { out.push('</ul>'); inUl = false }
        if (ln.trim()) out.push('<p>' + ln + '</p>')
      }
    }
    if (inTable) {
      var tableHtml = '<table>'
      for (var tr = 0; tr < tableRows.length; tr++) {
        var sep = /^[\-:|\s]+$/.test(tableRows[tr].join(''))
        if (sep) continue
        var cellTag = (tr === 0) ? 'th' : 'td'
        tableHtml += '<tr>'
        for (var tc = 0; tc < tableRows[tr].length; tc++) {
          tableHtml += '<' + cellTag + '>' + tableRows[tr][tc].trim() + '</' + cellTag + '>'
        }
        tableHtml += '</tr>'
      }
      tableHtml += '</table>'
      out.push(tableHtml)
    }
    if (inUl) out.push('</ul>')
    return out.join('\n')
  }

  // ===================== 消息渲染 =====================

  function appendMessage(role, content) {
    var container = document.getElementById('chatMessages')
    var now = new Date()
    var timeStr = now.getHours().toString().padStart(2, '0') + ':' + now.getMinutes().toString().padStart(2, '0')

    var wrapper = document.createElement('div')
    wrapper.className = 'chat-msg ' + role

    if (role === 'ai') {
      wrapper.innerHTML =
        '<div class="msg-avatar">AI</div>' +
        '<div>' +
          '<div class="msg-bubble markdown-body">' + renderMarkdown(content) + '</div>' +
          '<div class="msg-time">' + timeStr + '</div>' +
        '</div>'
    } else {
      wrapper.innerHTML =
        '<div class="msg-avatar">我</div>' +
        '<div>' +
          '<div class="msg-bubble">' + escapeHtml(content) + '</div>' +
          '<div class="msg-time">' + timeStr + '</div>' +
        '</div>'
    }
    container.appendChild(wrapper)
    container.scrollTop = container.scrollHeight
  }

  function appendStreamingPlaceholder() {
    var container = document.getElementById('chatMessages')
    var now = new Date()
    var timeStr = now.getHours().toString().padStart(2, '0') + ':' + now.getMinutes().toString().padStart(2, '0')
    var id = 'streaming-' + Date.now()

    var wrapper = document.createElement('div')
    wrapper.id = id
    wrapper.className = 'chat-msg ai'
    wrapper.innerHTML =
      '<div class="msg-avatar">AI</div>' +
      '<div>' +
        '<div class="msg-bubble"><span class="cursor-blink"></span></div>' +
        '<div class="msg-time">' + timeStr + '</div>' +
      '</div>'
    container.appendChild(wrapper)
    container.scrollTop = container.scrollHeight
    return id
  }

  function appendErrorMessage(errText) {
    var container = document.getElementById('chatMessages')
    var wrapper = document.createElement('div')
    wrapper.className = 'chat-msg ai'
    wrapper.innerHTML =
      '<div class="msg-avatar">AI</div>' +
      '<div>' +
        '<div class="msg-bubble error-bubble" style="background:#fff5f5;border:1px solid #fecaca;color:#dc2626;">' +
        escapeHtml(errText) +
        '<div style="margin-top:10px;text-align:right;">' +
          '<button onclick="retryMessage()" style="background:#ef4444;color:#fff;border:none;padding:4px 14px;border-radius:6px;cursor:pointer;font-size:0.82rem;font-family:var(--font-family);">重试</button>' +
        '</div></div>' +
      '</div>'
    container.appendChild(wrapper)
    container.scrollTop = container.scrollHeight
  }

  // ===================== SSE 流式接收 + 打字机 + Markdown 渲染 =====================

  async function streamAI(response, bubbleEl) {
    var reader = response.body.getReader()
    var decoder = new TextDecoder()
    var buffer = ''
    var aiReplyFull = ''
    var firstChunk = true
    var streamEnded = false
    var displayPos = 0
    var container = document.getElementById('chatMessages')

    // 打字机 Promise：定时器 20ms 推进 1~3 字符
    // 只有 displayPos 追上 aiReplyFull 且 streamEnded 才 resolve
    var typewriterDone = new Promise(function (resolve) {
      var timer = setInterval(function () {
        if (displayPos >= aiReplyFull.length && streamEnded) {
          clearInterval(timer)
          resolve()
          return
        }
        if (displayPos < aiReplyFull.length) {
          var chunkSize = Math.min(3, aiReplyFull.length - displayPos)
          displayPos += chunkSize
          var visible = aiReplyFull.substring(0, displayPos)
          bubbleEl.className = 'msg-bubble'
          bubbleEl.innerHTML = escapeHtml(visible).replace(/\n/g, '<br>')
          container.scrollTop = container.scrollHeight
        }
      }, 20)
    })

    // SSE 读取循环
    try {
      while (true) {
        var result = await reader.read()
        if (result.done) break

        buffer += decoder.decode(result.value, { stream: true })

        // 按 \n\n 或 \r\n\r\n 分割 SSE 事件
        var events = []
        var remaining = buffer
        var idx
        while ((idx = remaining.indexOf('\n\n')) !== -1) {
          events.push(remaining.substring(0, idx))
          remaining = remaining.substring(idx + 2)
        }
        while ((idx = remaining.indexOf('\r\n\r\n')) !== -1) {
          events.push(remaining.substring(0, idx))
          remaining = remaining.substring(idx + 4)
        }
        buffer = remaining

        for (var j = 0; j < events.length; j++) {
          // 逐行解析 SSE 事件：每行以 "data:" 开头，剥离前缀获取内容。
          // 内容为空字符串 → 这是 \n token → 追加换行符；否则追加内容本身。
          // 不依赖事件级模式匹配，直接在线级别处理，根除换行符丢失。
          var lines = events[j].split(/\r?\n/)
          for (var k = 0; k < lines.length; k++) {
            var rawLine = lines[k]
            if (!rawLine.startsWith('data:')) continue

            // 去除 "data:" 前缀（5字符），保留内容中的前导空格，再去除行尾 \r
            var content = rawLine.substring(5).replace(/\r$/, '')

            if (firstChunk) {
              firstChunk = false
              bubbleEl.innerHTML = ''
            }

            if (content === '') {
              aiReplyFull += '\n'
            } else {
              aiReplyFull += content
            }
          }
        }
      }
    } catch (readErr) {
      console.warn('SSE 流读取中断:', readErr)
    }

    // 标记流结束
    streamEnded = true

    // 等待打字机自然追完所有文本
    await typewriterDone

    // 打字完成 → 整体 Markdown 渲染
    if (aiReplyFull) {
      bubbleEl.className = 'msg-bubble markdown-body'
      try {
        bubbleEl.innerHTML = renderMarkdown(aiReplyFull)
      } catch (renderErr) {
        console.warn('Markdown 渲染失败:', renderErr)
        bubbleEl.className = 'msg-bubble'
        bubbleEl.innerHTML = escapeHtml(aiReplyFull).replace(/\n/g, '<br>')
      }
      container.scrollTop = container.scrollHeight
    }

    return aiReplyFull
  }

  // ===================== 发送消息 =====================

  async function sendMessage(optionalText) {
    var input = document.getElementById('chatInput')
    var text = optionalText ? String(optionalText) : input.value.trim()
    if (!text) return

    if (isFirstMessage) {
      document.getElementById('chatMessages').innerHTML = ''
      isFirstMessage = false
    }

    // 用户消息
    appendMessage('user', text)
    lastQuestion = text
    retryCount = 0
    input.value = ''
    input.focus()

    // 流式占位
    var streamingId = appendStreamingPlaceholder()
    var bubbleEl = document.getElementById(streamingId).querySelector('.msg-bubble')
    bubbleEl.innerHTML = '<div class="thinking"><span></span><span></span><span></span></div>'

    var abortController = new AbortController()
    currentTimeoutId = setTimeout(function () { abortController.abort() }, 120000)

    try {
      var response = await fetch('/api/ai/query', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Authorization': 'Bearer ' + (localStorage.getItem('token') || '')
        },
        body: JSON.stringify({ question: text }),
        signal: abortController.signal
      })

      clearTimeout(currentTimeoutId)
      currentTimeoutId = null

      if (!response.ok) {
        var errorText = '服务器错误（HTTP ' + response.status + '）'
        try {
          var errBody = await response.text()
          if (errBody) {
            var parsed
              try { parsed = JSON.parse(errBody) } catch (_) { parsed = null }
            if (parsed && parsed.message) {
              errorText = parsed.message
            } else {
              errorText += ': ' + errBody.substring(0, 200)
            }
          }
        } catch (_) {}
        bubbleEl.className = 'msg-bubble'
        bubbleEl.innerHTML = ''
        appendErrorMessage(errorText)
        return
      }

      // SSE 流式接收 → 打字机 → Markdown 渲染
      var aiReplyFull = await streamAI(response, bubbleEl)

      // 更新上下文
      if (aiReplyFull) {
        context += '\nUser: ' + text + '\nAI: ' + aiReplyFull
        retryCount = 0
      } else {
        bubbleEl.className = 'msg-bubble'
        bubbleEl.innerHTML = ''
      }

      // 刷新历史列表
      try { loadChatHistory() } catch (e) { /* 静默 */ }

    } catch (err) {
      if (currentTimeoutId) { clearTimeout(currentTimeoutId); currentTimeoutId = null }
      if (err.name === 'AbortError') {
        bubbleEl.className = 'msg-bubble'
        bubbleEl.innerHTML = ''
        appendErrorMessage('请求超时（120秒），AI 服务未响应，请重试。')
      } else {
        var existingContent = bubbleEl ? bubbleEl.innerHTML || '' : ''
        if (!existingContent || existingContent === '' || existingContent.indexOf('thinking') !== -1) {
          bubbleEl.className = 'msg-bubble'
          bubbleEl.innerHTML = ''
          appendErrorMessage('请求失败: ' + (err.message || '未知错误'))
        }
        // 有部分内容则保留
      }
      try { loadChatHistory() } catch (e) { /* 静默 */ }
    }
  }

  // ===================== 重试 =====================

  function retryMessage() {
    if (!lastQuestion) return
    retryCount++
    var container = document.getElementById('chatMessages')
    var lastErr = container.querySelector('.chat-msg.ai:last-child')
    if (lastErr) lastErr.remove()
    sendMessage(lastQuestion)
  }

  // ===================== 快捷提问 =====================

  function askQuick(question) {
    document.getElementById('chatInput').value = question
    sendMessage()
  }

  // ===================== 侧边栏交互 =====================

  function toggleSidebar() {
    var sidebar = document.getElementById('chatSidebar')
    var overlay = document.getElementById('sidebarOverlay')
    sidebar.classList.toggle('open')
    overlay.classList.toggle('show')
  }

  function closeSidebar() {
    var sidebar = document.getElementById('chatSidebar')
    var overlay = document.getElementById('sidebarOverlay')
    sidebar.classList.remove('open')
    overlay.classList.remove('show')
  }

  function openSidebar() {
    var sidebar = document.getElementById('chatSidebar')
    var overlay = document.getElementById('sidebarOverlay')
    sidebar.classList.add('open')
    overlay.classList.add('show')
  }

  function closeAllDropdowns() {
    if (openDropdownId) {
      var menu = document.getElementById('dropdown-' + openDropdownId)
      if (menu) menu.classList.remove('show')
      openDropdownId = null
    }
  }

  function toggleDropdown(id) {
    closeAllDropdowns()
    var menu = document.getElementById('dropdown-' + id)
    if (menu) {
      menu.classList.add('show')
      openDropdownId = id
    }
  }

  // ===================== 历史记录 API =====================

  function renderHistoryList() {
    var container = document.getElementById('historyList')
    if (!historyData || historyData.length === 0) {
      container.innerHTML =
        '<div class="sidebar-empty">' +
          '<svg xmlns="http://www.w3.org/2000/svg" width="36" height="36" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round">' +
            '<path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"></path>' +
          '</svg>' +
          '<span>暂无对话记录</span>' +
        '</div>'
      return
    }

    var html = ''
    for (var i = 0; i < historyData.length; i++) {
      var item = historyData[i]
      var activeClass = (currentHistoryId === item.id) ? ' active' : ''
      var title = truncateTitle(item.question || '', 20)
      var date = formatDate(item.createTime)
      html +=
        '<div class="history-item' + activeClass + '" id="historyItem-' + item.id + '" onclick="loadConversation(' + item.id + ')">' +
          '<div class="item-icon">' +
            '<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' +
              '<path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"></path>' +
            '</svg>' +
          '</div>' +
          '<div class="item-info">' +
            '<div class="item-title">' + escapeHtml(title) + '</div>' +
            '<div class="item-date">' + date + '</div>' +
          '</div>' +
          '<button class="item-more" id="moreBtn-' + item.id + '" onclick="event.stopPropagation();toggleDropdown(' + item.id + ')" title="更多操作">' +
            '<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" viewBox="0 0 24 24" fill="currentColor">' +
              '<circle cx="12" cy="5" r="2"></circle><circle cx="12" cy="12" r="2"></circle><circle cx="12" cy="19" r="2"></circle>' +
            '</svg>' +
          '</button>' +
          '<div class="dropdown-menu" id="dropdown-' + item.id + '">' +
            '<button class="menu-item danger" onclick="event.stopPropagation();deleteConversation(' + item.id + ')">' +
              '<svg xmlns="http://www.w3.org/2000/svg" width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">' +
                '<polyline points="3 6 5 6 21 6"></polyline>' +
                '<path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"></path>' +
              '</svg>' +
              '删除' +
            '</button>' +
          '</div>' +
        '</div>'
    }
    container.innerHTML = html
  }

  async function loadChatHistory() {
    try {
      var resp = await api.get('/ai/chat-history')
      historyData = resp.data || []
      renderHistoryList()
    } catch (err) {
      console.warn('加载聊天历史失败', err)
    }
  }

  function loadConversation(id) {
    closeAllDropdowns()
    var item = null
    for (var i = 0; i < historyData.length; i++) {
      if (historyData[i].id === id) { item = historyData[i]; break }
    }
    if (!item) return

    currentHistoryId = id
    renderHistoryList()

    // 渲染到聊天区
    var container = document.getElementById('chatMessages')
    container.innerHTML = ''
    isFirstMessage = false

    // 渲染用户提问
    if (item.question) {
      var qTimeStr = formatTime(item.createTime)
      var qDiv = document.createElement('div')
      qDiv.className = 'chat-msg user'
      qDiv.innerHTML =
        '<div class="msg-avatar">我</div>' +
        '<div>' +
          '<div class="msg-bubble">' + escapeHtml(item.question) + '</div>' +
          '<div class="msg-time">' + qTimeStr + '</div>' +
        '</div>'
      container.appendChild(qDiv)
    }

    // 渲染 AI 回答
    if (item.answer) {
      var aTimeStr = formatTime(item.createTime)
      var aDiv = document.createElement('div')
      aDiv.className = 'chat-msg ai'
      aDiv.innerHTML =
        '<div class="msg-avatar">AI</div>' +
        '<div>' +
          '<div class="msg-bubble markdown-body">' + renderMarkdown(item.answer) + '</div>' +
          '<div class="msg-time">' + aTimeStr + '</div>' +
        '</div>'
      container.appendChild(aDiv)
    }

    container.scrollTop = container.scrollHeight

    // 设置上下文，方便继续对话
    context = '\nUser: ' + (item.question || '') + '\nAI: ' + (item.answer || '')

    // 移动端关闭侧边栏
    closeSidebar()
  }

  async function deleteConversation(id) {
    closeAllDropdowns()
    try {
      var resp = await fetch('/api/ai/chat-history/' + id, {
        method: 'DELETE',
        headers: { 'Authorization': 'Bearer ' + (localStorage.getItem('token') || '') }
      })
      var data = await resp.json()
      if (data && (data.code === 200 || data.code === 0)) {
        historyData = historyData.filter(function (item) { return item.id !== id })
        if (currentHistoryId === id) {
          currentHistoryId = null
          clearChatArea()
        }
        renderHistoryList()
      } else {
        alert('删除失败：' + ((data && data.message) || '请稍后重试'))
      }
    } catch (err) {
      console.warn('删除历史失败', err)
      alert('删除失败，请稍后重试')
    }
  }

  async function clearAllHistory() {
    if (!confirm('确定要清空全部对话历史吗？此操作将删除所有数据库记录，不可恢复。')) return

    try {
      var resp = await fetch('/api/ai/chat-history', {
        method: 'DELETE',
        headers: { 'Authorization': 'Bearer ' + (localStorage.getItem('token') || '') }
      })
      var data = await resp.json()
      if (data && (data.code === 200 || data.code === 0)) {
        historyData = []
        currentHistoryId = null
        renderHistoryList()
        clearChatArea()
      } else {
        alert('清空失败：' + ((data && data.message) || '请稍后重试'))
      }
    } catch (err) {
      console.warn('清空历史失败', err)
      alert('清空失败，请稍后重试')
    }
  }

  function newConversation() {
    closeAllDropdowns()
    currentHistoryId = null
    renderHistoryList()
    clearChatArea()
    closeSidebar()
  }

  function clearChatArea() {
    var container = document.getElementById('chatMessages')
    container.innerHTML =
      '<div class="empty-chat">' +
        '<div class="empty-icon">🤖</div>' +
        '<h3>AI 学习助手</h3>' +
        '<p>我可以帮你解答学习中的疑问、分析考试错题、提供学习建议。点击上方快捷问题或直接输入吧~</p>' +
      '</div>'
    isFirstMessage = true
    context = ''
  }

  // ===================== 向外暴露 =====================

  window.sendMessage = sendMessage
  window.askQuick = askQuick
  window.retryMessage = retryMessage
  window.toggleSidebar = toggleSidebar
  window.closeSidebar = closeSidebar
  window.openSidebar = openSidebar
  window.newConversation = newConversation
  window.clearAllHistory = clearAllHistory
  window.loadConversation = loadConversation
  window.openConversation = loadConversation
  window.toggleDropdown = toggleDropdown
  window.deleteConversation = deleteConversation
  window.clearChatArea = clearChatArea
  window.loadChatHistory = loadChatHistory
  window.renderHistoryList = renderHistoryList
  window.escapeHtml = escapeHtml
  window.renderMarkdown = renderMarkdown
  window.appendMessage = appendMessage
  window.appendStreamingPlaceholder = appendStreamingPlaceholder
  window.appendErrorMessage = appendErrorMessage

  // ===================== 初始化 =====================

  function init() {
    if (!getCurrentUser()) { window.location.href = '/auth/login'; return }
    loadChatHistory()
    // 全局点击关闭下拉菜单
    document.addEventListener('click', function (e) {
      if (openDropdownId) {
        var menu = document.getElementById('dropdown-' + openDropdownId)
        var btn = document.getElementById('moreBtn-' + openDropdownId)
        if (menu && btn && !menu.contains(e.target) && !btn.contains(e.target)) {
          closeAllDropdowns()
        }
      }
    })
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', init)
  } else {
    init()
  }

})()
