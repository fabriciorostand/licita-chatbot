import {
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  type ChangeEvent,
  type DragEvent,
  type FormEvent,
  type KeyboardEvent,
} from 'react'
import ReactMarkdown, { type Components } from 'react-markdown'
import remarkGfm from 'remark-gfm'
import {
  ApiError,
  CHAT_ID_STORAGE_KEY,
  FAILED_MESSAGE_STORAGE_KEY,
  INVALID_MESSAGE_STATUS,
  MAX_MESSAGE_CHARACTERS,
  TITLE_GENERATION_FAILED_STATUS,
  getChatHistory,
  listChats,
  sendFirstMessageStream,
  sendMessageStream,
  uploadFile,
  type ChatResponse,
  type FailedMessageDraft,
  type MessageFileResponse,
  type MessageStreamChunk,
  type UploadedFileType,
} from './lib/api'

const focusRingClasses =
  'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#22d3ee]'

const iconButtonClasses = `icon-button ${focusRingClasses}`
const stagedFileActionClasses = `file-action ${iconButtonClasses}`

interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  progress?: string
  sources?: string[]
  files?: MessageFileResponse[]
  pending?: boolean
  error?: boolean
}

/** Arquivo escolhido (ou arrastado) que ainda não foi enviado na mensagem. */
interface StagedFile {
  localId: string
  file: File
  name: string
  status: 'uploading' | 'ready' | 'error'
  uploadedId?: string
  pageCount?: number
  emptyPages?: number[]
  type?: UploadedFileType | null
  errorMessage?: string
}

/** Mesmo limite do multipart no backend (`spring.servlet.multipart.max-file-size`). */
const MAX_FILE_SIZE_BYTES = 20 * 1024 * 1024

function chatTitle(chat: ChatResponse): string {
  return chat.title?.trim() || 'Conversa sem título'
}

function readFailedMessageDraft(): FailedMessageDraft | null {
  try {
    const raw = localStorage.getItem(FAILED_MESSAGE_STORAGE_KEY)
    if (!raw) return null

    const parsed = JSON.parse(raw) as Partial<FailedMessageDraft>
    if (
      (typeof parsed.chatId !== 'string' && parsed.chatId !== null) ||
      typeof parsed.text !== 'string' ||
      typeof parsed.failedAt !== 'number'
    ) {
      return null
    }
    return { chatId: parsed.chatId, text: parsed.text, failedAt: parsed.failedAt }
  } catch {
    return null
  }
}

function saveFailedMessageDraft(draft: FailedMessageDraft): void {
  try {
    localStorage.setItem(FAILED_MESSAGE_STORAGE_KEY, JSON.stringify(draft))
  } catch {
    // Sem armazenamento disponível, a mensagem continua só na tela atual.
  }
}

function clearFailedMessageDraft(): void {
  try {
    localStorage.removeItem(FAILED_MESSAGE_STORAGE_KEY)
  } catch {
    // Sem armazenamento disponível, nada a limpar.
  }
}

function createLocalId(): string {
  if (typeof crypto !== 'undefined' && 'randomUUID' in crypto) {
    return crypto.randomUUID()
  }
  return `${Date.now()}-${Math.random().toString(36).slice(2)}`
}

/** MIME do `.xlsx` (planilha de custos) aceito junto do PDF pelo `/api/files`. */
const XLSX_MIME_TYPE =
  'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'

function isPdfFile(file: File): boolean {
  return (
    file.type === 'application/pdf' ||
    file.name.toLowerCase().endsWith('.pdf')
  )
}

function isXlsxFile(file: File): boolean {
  return (
    file.type === XLSX_MIME_TYPE ||
    file.name.toLowerCase().endsWith('.xlsx')
  )
}

function isSupportedFile(file: File): boolean {
  return isPdfFile(file) || isXlsxFile(file)
}

function formatFileSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1).replace('.', ',')} KB`
  }
  return `${(bytes / (1024 * 1024)).toFixed(1).replace('.', ',')} MB`
}

function Brand() {
  return (
    <span className="brand">
      <img src="/favicon.svg" alt="" width="30" height="30" />
      <span>Licit<span className="text-[#67e8f9]">AI</span></span>
    </span>
  )
}

const suggestions = [
  {
    label: 'Analisar edital',
    prompt: 'Quais são os requisitos de habilitação e os prazos deste edital?',
    icon: 'M14 2H5v20h14V7l-5-5Zm0 0v5h5M9 12h6m-6 4h4',
  },
  {
    label: 'Consultar PNCP',
    prompt: 'Busque no PNCP os resultados e os preços do certame ',
    icon: 'M16.5 16.5 21 21M18 10.5a7.5 7.5 0 1 1-15 0 7.5 7.5 0 1 1 15 0Z',
  },
  {
    label: 'Simular lance',
    prompt: 'Com base na planilha de custos, qual seria o lucro para um lance de R$ ',
    icon: 'M5 2h14v20H5zM9 6h6M9 11h.1m2.9 0h.1m2.9 0h.1M9 14.5h.1m2.9 0h.1m2.9 0V18M9 18h.1m2.9 0h.1',
  },
  {
    label: 'Consultar legislação',
    prompt: 'O que diz a legislação de licitações sobre ',
    icon: 'M12 3v18m-5 0h10M3 7l9-2 9 2M5 7l-3 8h6L5 7Zm14 0-3 8h6l-3-8ZM2 15q3 4 6 0m8 0q3 4 6 0',
  },
]

function LineIcon({ path }: { path: string }) {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="1.75" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={path} />
    </svg>
  )
}

function PlusIcon({ className }: { className?: string }) {
  return (
    <svg
      viewBox="0 0 24 24"
      width="20"
      height="20"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      aria-hidden="true"
      focusable="false"
      className={className}
    >
      <path d="M12 5v14" />
      <path d="M5 12h14" />
    </svg>
  )
}

function PaperclipIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="18"
      height="18"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      <path d="m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l8.57-8.57A4 4 0 1 1 18 8.84l-8.59 8.57a2 2 0 0 1-2.83-2.83l8.49-8.48" />
    </svg>
  )
}

function FileIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="16"
      height="16"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      <path d="M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z" />
      <path d="M14 2v4a2 2 0 0 0 2 2h4" />
    </svg>
  )
}

function UploadIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="36"
      height="36"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.6"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
      <path d="m17 8-5-5-5 5" />
      <path d="M12 3v12" />
    </svg>
  )
}

function CloseIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="14"
      height="14"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      aria-hidden="true"
      focusable="false"
    >
      <path d="M18 6 6 18" />
      <path d="m6 6 12 12" />
    </svg>
  )
}

function RetryIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="14"
      height="14"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      <path d="M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8" />
      <path d="M3 3v5h5" />
    </svg>
  )
}

function NewChatIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="20"
      height="20"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.9"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M11 4H8a4 4 0 0 0-4 4v8a4 4 0 0 0 4 4h8a4 4 0 0 0 4-4v-3" />
      <path d="m9 15 .8-3.6 7.6-7.6a1.98 1.98 0 0 1 2.8 2.8l-7.6 7.6L9 15Z" />
    </svg>
  )
}

function MenuIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="22"
      height="22"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      aria-hidden="true"
      focusable="false"
    >
      <path d="M4 6h16" />
      <path d="M4 12h16" />
      <path d="M4 18h16" />
    </svg>
  )
}

function PanelIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="20"
      height="20"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      aria-hidden="true"
      focusable="false"
    >
      <rect x="3" y="4" width="18" height="16" rx="2" />
      <path d="M9.5 4v16" />
    </svg>
  )
}

function TaskStatus({ children }: { children: string }) {
  return (
    <span className="task-status" role="status">
      {children}
    </span>
  )
}

const markdownComponents: Components = {
  table: ({ children }) => (
    <div className="table-scroll" role="region" aria-label="Tabela da resposta" tabIndex={0}>
      <table>{children}</table>
    </div>
  ),
}

function AssistantMessage({ message }: { message: ChatMessage }) {
  return (
    <div className="assistant-message">
      <span className="sr-only">LicitAI</span>
      {message.content.trim() && (
        <div
          className={`markdown${message.error ? ' text-[#fda4af]' : ''}`}
        >
          <ReactMarkdown
            remarkPlugins={[remarkGfm]}
            disallowedElements={['img', 'a']}
            unwrapDisallowed
            components={markdownComponents}
          >
            {message.content}
          </ReactMarkdown>
        </div>
      )}

      {message.pending && message.progress && (
        <div className={message.content.trim() ? 'mt-3' : undefined}>
          <TaskStatus>{message.progress}</TaskStatus>
        </div>
      )}

      {message.sources && message.sources.length > 0 && (
        <div className="mt-3.5 border-t border-[rgba(148,163,184,0.18)] pt-3 text-[13px] text-[#8fa6ba]">
          <span>Fontes:</span>
          <ul className="mt-1.5 mb-0 list-disc pl-[18px]">
            {message.sources.map((source, index) => (
              <li
                key={`${source}-${index}`}
                className="mt-1 [overflow-wrap:anywhere]"
              >
                {source}
              </li>
            ))}
          </ul>
        </div>
      )}
    </div>
  )
}

function App() {
  const [messages, setMessages] = useState<ChatMessage[]>([])
  const [input, setInput] = useState('')
  const [isLoadingHistory, setIsLoadingHistory] = useState(true)
  const [isStreaming, setIsStreaming] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const [chats, setChats] = useState<ChatResponse[]>([])
  const [activeChatId, setActiveChatId] = useState<string | null>(null)
  const [isLoadingChats, setIsLoadingChats] = useState(true)
  const [chatsError, setChatsError] = useState<string | null>(null)
  const [query, setQuery] = useState<string | null>(null)
  const isSearchOpen = query !== null
  const [mobile, setMobile] = useState(() => window.innerWidth <= 860)
  const [isSidebarOpen, setIsSidebarOpen] = useState(!mobile)
  const [stagedFiles, setStagedFiles] = useState<StagedFile[]>([])
  const [isAttachMenuOpen, setIsAttachMenuOpen] = useState(false)
  const [isDraggingOver, setIsDraggingOver] = useState(false)
  const [attachNotice, setAttachNotice] = useState<string | null>(null)

  const chatIdRef = useRef<string | null>(null)
  const loadSeqRef = useRef(0)
  const sidebarToggleRef = useRef<HTMLButtonElement>(null)
  const sidebarCloseRef = useRef<HTMLButtonElement>(null)
  const searchToggleRef = useRef<HTMLButtonElement>(null)
  const searchInputRef = useRef<HTMLInputElement>(null)
  const threadRef = useRef<HTMLDivElement>(null)
  const followReply = useRef(true)
  const textareaRef = useRef<HTMLTextAreaElement>(null)
  const abortControllerRef = useRef<AbortController | null>(null)
  const fileInputRef = useRef<HTMLInputElement>(null)
  const attachMenuRef = useRef<HTMLDivElement>(null)
  const composerAreaRef = useRef<HTMLDivElement>(null)
  const uploadControllersRef = useRef(new Map<string, AbortController>())
  const dragCounterRef = useRef(0)

  const isComposerBlocked = isLoadingHistory || isStreaming

  // Respeita quem volta para ler o início de uma resposta longa.
  useEffect(() => {
    const thread = threadRef.current
    if (thread && followReply.current) thread.scrollTop = thread.scrollHeight
  }, [messages, isLoadingHistory])

  useEffect(() => {
    if (window.innerWidth > 860) textareaRef.current?.focus()
    const mobile = window.matchMedia('(max-width: 860px)')
    const syncSidebar = () => {
      setQuery(null)
      setMobile(mobile.matches)
      setIsSidebarOpen(!mobile.matches)
    }
    mobile.addEventListener('change', syncSidebar)
    return () => mobile.removeEventListener('change', syncSidebar)
  }, [])

  useEffect(() => {
    if (isSidebarOpen && window.innerWidth <= 860) sidebarCloseRef.current?.focus()
  }, [isSidebarOpen])

  function closeSidebar() {
    setQuery(null)
    setIsSidebarOpen(false)
    requestAnimationFrame(() => sidebarToggleRef.current?.focus())
  }

  function closeSearch() {
    setQuery(null)
    searchToggleRef.current?.focus()
  }

  // Cancela uploads em andamento ao sair da tela.
  useEffect(
    () => () => {
      uploadControllersRef.current.forEach((controller) =>
        controller.abort(),
      )
      uploadControllersRef.current.clear()
    },
    [],
  )

  // No rodapé, reserve apenas o espaço que as ações realmente ocupam.
  useLayoutEffect(() => {
    const area = composerAreaRef.current
    const menu = attachMenuRef.current?.querySelector<HTMLElement>('[role="menu"]')
    if (!isAttachMenuOpen || !area || !menu || messages.length === 0) return

    const reserveSpace = () => area.style.setProperty('--menu-height', `${menu.offsetHeight}px`)
    reserveSpace()
    const observer = new ResizeObserver(reserveSpace)
    observer.observe(menu)
    return () => {
      observer.disconnect()
      area.style.removeProperty('--menu-height')
    }
  }, [isAttachMenuOpen, messages.length])

  // Fecha o menu do botão + ao clicar fora ou apertar Escape. (Ele também
  // se fecha ao enviar a mensagem e ao trocar de conversa, que é quando o
  // compositor fica bloqueado.)
  useEffect(() => {
    if (!isAttachMenuOpen) return
    attachMenuRef.current?.querySelector<HTMLButtonElement>('[role="menuitem"]')?.focus()

    const handlePointerDown = (event: PointerEvent) => {
      if (
        attachMenuRef.current &&
        !attachMenuRef.current.contains(event.target as Node)
      ) {
        setIsAttachMenuOpen(false)
      }
    }
    const handleKeyDown = (event: { key: string }) => {
      if (event.key === 'Escape') {
        setIsAttachMenuOpen(false)
        attachMenuRef.current?.querySelector('button')?.focus()
      }
    }

    document.addEventListener('pointerdown', handlePointerDown)
    document.addEventListener('keydown', handleKeyDown)
    return () => {
      document.removeEventListener('pointerdown', handlePointerDown)
      document.removeEventListener('keydown', handleKeyDown)
    }
  }, [isAttachMenuOpen])

  const clearStagedFiles = useCallback(() => {
    uploadControllersRef.current.forEach((controller) => controller.abort())
    uploadControllersRef.current.clear()
    setStagedFiles([])
    setAttachNotice(null)
    setIsAttachMenuOpen(false)
  }, [])

  const rememberCreatedChat = useCallback((created: ChatResponse) => {
    chatIdRef.current = created.chatId
    setActiveChatId(created.chatId)
    localStorage.setItem(CHAT_ID_STORAGE_KEY, created.chatId)
    setChats((current) =>
      current.some((chat) => chat.chatId === created.chatId)
        ? current
        : [created, ...current],
    )
  }, [])

  const refreshChats = useCallback(async (): Promise<ChatResponse[] | null> => {
    try {
      const list = await listChats()
      setChats(list)
      setChatsError(null)
      return list
    } catch {
      setChatsError('Não foi possível carregar suas conversas anteriores.')
      return null
    }
  }, [])

  const loadChatById = useCallback(
    async (chatId: string): Promise<boolean> => {
      followReply.current = true
      const seq = ++loadSeqRef.current

      chatIdRef.current = chatId
      setActiveChatId(chatId)
      localStorage.setItem(CHAT_ID_STORAGE_KEY, chatId)
      setMessages([])
      setNotice(null)
      clearStagedFiles()
      setIsLoadingHistory(true)

      try {
        const history = await getChatHistory(chatId)
        if (seq !== loadSeqRef.current) return false

        setMessages(
          history.map((item) => ({
            id: item.id,
            role: item.sender === 'USER' ? 'user' : 'assistant',
            content: item.content,
            files: item.files && item.files.length > 0 ? item.files : undefined,
          })),
        )

        const failedDraft = readFailedMessageDraft()
        if (failedDraft?.chatId === chatId) {
          setInput(failedDraft.text)
        }
        return true
      } catch (error) {
        if (seq !== loadSeqRef.current) return false

        if (error instanceof ApiError && error.status === 404) {
          setChats((current) =>
            current.filter((chat) => chat.chatId !== chatId),
          )
          chatIdRef.current = null
          setActiveChatId(null)
          localStorage.removeItem(CHAT_ID_STORAGE_KEY)
          if (readFailedMessageDraft()?.chatId === chatId) {
            clearFailedMessageDraft()
          }
          return true
        }

        throw error
      } finally {
        if (seq === loadSeqRef.current) setIsLoadingHistory(false)
      }
    },
    [clearStagedFiles],
  )

  useEffect(() => {
    let cancelled = false

    async function loadInitial() {
      try {
        await refreshChats()
        if (cancelled) return

        const storedChatId = localStorage.getItem(CHAT_ID_STORAGE_KEY)

        if (!storedChatId) {
          const failedDraft = readFailedMessageDraft()
          if (failedDraft?.chatId === null) {
            setInput(failedDraft.text)
          }
          return
        }

        await loadChatById(storedChatId)
      } catch {
        if (!cancelled) {
          setNotice(
            'Não foi possível conectar ao servidor. Verifique se a API está no ar e tente enviar uma mensagem novamente.',
          )
        }
      } finally {
        if (!cancelled) {
          setIsLoadingHistory(false)
          setIsLoadingChats(false)
        }
      }
    }

    void loadInitial()

    return () => {
      cancelled = true
      loadSeqRef.current += 1
      abortControllerRef.current?.abort()
    }
  }, [loadChatById, refreshChats])

  useEffect(() => {
    const textarea = textareaRef.current
    if (!textarea) return
    textarea.style.height = 'auto'
    const minHeight =
      Number.parseFloat(window.getComputedStyle(textarea).minHeight) || 0
    textarea.style.height = `${Math.min(
      Math.max(textarea.scrollHeight, minHeight),
      200,
    )}px`
  }, [input, mobile, messages.length])

  const appendToAssistantMessage = useCallback(
    (assistantId: string, chunk: MessageStreamChunk) => {
      setMessages((current) =>
        current.map((message) => {
          if (message.id !== assistantId) return message
          return {
            ...message,
            content: message.content + chunk.content,
            progress: chunk.content.trim()
              ? undefined
              : chunk.progress || message.progress,
            sources:
              chunk.sources && chunk.sources.length > 0
                ? chunk.sources
                : message.sources,
            pending: !chunk.done,
          }
        }),
      )
    },
    [],
  )

  const markAssistantMessageAsError = useCallback(
    (assistantId: string, text: string) => {
      setMessages((current) =>
        current.map((message) =>
          message.id === assistantId
            ? { ...message, content: text, pending: false, error: true }
            : message,
        ),
      )
    },
    [],
  )

  const adoptCreatedChatId = useCallback(
    (chatId: string) => {
      rememberCreatedChat({
        chatId,
        title: null,
        createdAt: new Date().toISOString(),
      })
    },
    [rememberCreatedChat],
  )

  const streamAssistantReply = useCallback(
    async (userText: string, assistantId: string, fileIds: string[] = []) => {
      const controller = new AbortController()
      abortControllerRef.current = controller
      const appendChunk = (chunk: MessageStreamChunk) =>
        appendToAssistantMessage(assistantId, chunk)

      const currentChatId = chatIdRef.current
      if (!currentChatId) {
        await sendFirstMessageStream(
          userText,
          appendChunk,
          controller.signal,
          adoptCreatedChatId,
          fileIds,
        )
        return
      }

      try {
        await sendMessageStream(
          currentChatId,
          userText,
          appendChunk,
          controller.signal,
          fileIds,
        )
      } catch (error) {
        if (!(error instanceof ApiError) || error.status !== 404) {
          throw error
        }

        // O chat sumiu no servidor: a conversa volta a ser uma ainda não criada.
        chatIdRef.current = null
        setActiveChatId(null)
        localStorage.removeItem(CHAT_ID_STORAGE_KEY)
        await sendFirstMessageStream(
          userText,
          appendChunk,
          controller.signal,
          adoptCreatedChatId,
          fileIds,
        )
      }
    },
    [adoptCreatedChatId, appendToAssistantMessage],
  )

  const startFileUpload = useCallback((localId: string, file: File) => {
    uploadControllersRef.current.get(localId)?.abort()
    const controller = new AbortController()
    uploadControllersRef.current.set(localId, controller)

    uploadFile(file, controller.signal)
      .then((uploaded) => {
        setStagedFiles((current) => {
          // O backend deduplica pelo conteúdo: se outro anexo já é esse
          // mesmo arquivo, este sai da lista em vez de duplicar.
          if (
            current.some(
              (staged) =>
                staged.localId !== localId && staged.uploadedId === uploaded.id,
            )
          ) {
            return current.filter((staged) => staged.localId !== localId)
          }
          return current.map((staged) =>
            staged.localId === localId
              ? {
                  ...staged,
                  name: uploaded.name,
                  status: 'ready' as const,
                  uploadedId: uploaded.id,
                  pageCount: uploaded.pageCount,
                  emptyPages: uploaded.emptyPages,
                  type: uploaded.type,
                  errorMessage: undefined,
                }
              : staged,
          )
        })
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) return
        const message =
          error instanceof ApiError
            ? error.message
            : 'Não foi possível enviar o arquivo. Tente de novo.'
        setStagedFiles((current) =>
          current.map((staged) =>
            staged.localId === localId
              ? { ...staged, status: 'error' as const, errorMessage: message }
              : staged,
          ),
        )
      })
      .finally(() => {
        if (uploadControllersRef.current.get(localId) === controller) {
          uploadControllersRef.current.delete(localId)
        }
      })
  }, [])

  const addFiles = (fileList: FileList | File[]) => {
    if (isComposerBlocked) return

    const selected = Array.from(fileList)
    if (selected.length === 0) return

    let invalidCount = 0
    let oversizedCount = 0
    let duplicateCount = 0
    const accepted: StagedFile[] = []

    for (const file of selected) {
      if (!isSupportedFile(file)) {
        invalidCount += 1
        continue
      }
      if (file.size > MAX_FILE_SIZE_BYTES) {
        oversizedCount += 1
        continue
      }
      const isDuplicate =
        stagedFiles.some(
          (staged) =>
            staged.file.name === file.name &&
            staged.file.size === file.size &&
            staged.file.lastModified === file.lastModified,
        ) ||
        accepted.some(
          (staged) =>
            staged.file.name === file.name &&
            staged.file.size === file.size &&
            staged.file.lastModified === file.lastModified,
        )
      if (isDuplicate) {
        duplicateCount += 1
        continue
      }
      accepted.push({
        localId: createLocalId(),
        file,
        name: file.name,
        status: 'uploading',
      })
    }

    const notices: string[] = []
    if (invalidCount > 0) {
      notices.push(
        `Não foi possível adicionar ${invalidCount} ${invalidCount > 1 ? 'arquivos' : 'arquivo'}: envie apenas PDFs ou planilhas (.xlsx).`,
      )
    }
    if (oversizedCount > 0) {
      notices.push(
        `${oversizedCount} ${oversizedCount > 1 ? 'arquivos maiores' : 'arquivo maior'} que 20 MB não foi adicionado.`,
      )
    }
    if (duplicateCount > 0) {
      notices.push(
        `${duplicateCount} ${duplicateCount > 1 ? 'arquivos já estavam' : 'arquivo já estava'} anexado${duplicateCount > 1 ? 's' : ''}.`,
      )
    }
    setAttachNotice(notices.length > 0 ? notices.join(' ') : null)

    if (accepted.length === 0) return
    setStagedFiles((current) => [...current, ...accepted])
    accepted.forEach((staged) => startFileUpload(staged.localId, staged.file))
  }

  const removeStagedFile = (localId: string) => {
    if (isComposerBlocked) return
    uploadControllersRef.current.get(localId)?.abort()
    uploadControllersRef.current.delete(localId)
    setStagedFiles((current) =>
      current.filter((staged) => staged.localId !== localId),
    )
  }

  const retryStagedFile = (localId: string) => {
    if (isComposerBlocked) return
    const staged = stagedFiles.find((item) => item.localId === localId)
    if (!staged || staged.status !== 'error') return
    setStagedFiles((current) =>
      current.map((item) =>
        item.localId === localId
          ? { ...item, status: 'uploading' as const, errorMessage: undefined }
          : item,
      ),
    )
    startFileUpload(localId, staged.file)
  }

  const handleFileInputChange = (event: ChangeEvent<HTMLInputElement>) => {
    if (event.target.files) addFiles(event.target.files)
    // Limpa o campo para permitir escolher o mesmo arquivo de novo depois
    // de removê-lo da lista de anexos.
    event.target.value = ''
  }

  const openFilePicker = () => {
    setIsAttachMenuOpen(false)
    attachMenuRef.current?.querySelector('button')?.focus()
    fileInputRef.current?.click()
  }

  const handleDragEnter = (event: DragEvent<HTMLDivElement>) => {
    if (!event.dataTransfer.types.includes('Files')) return
    event.preventDefault()
    dragCounterRef.current += 1
    if (!isComposerBlocked) setIsDraggingOver(true)
  }

  const handleDragOver = (event: DragEvent<HTMLDivElement>) => {
    if (!event.dataTransfer.types.includes('Files')) return
    event.preventDefault()
    event.dataTransfer.dropEffect = 'copy'
  }

  const handleDragLeave = (event: DragEvent<HTMLDivElement>) => {
    if (!event.dataTransfer.types.includes('Files')) return
    dragCounterRef.current -= 1
    if (dragCounterRef.current <= 0) {
      dragCounterRef.current = 0
      setIsDraggingOver(false)
    }
  }

  const handleDrop = (event: DragEvent<HTMLDivElement>) => {
    if (!event.dataTransfer.types.includes('Files')) return
    event.preventDefault()
    dragCounterRef.current = 0
    setIsDraggingOver(false)
    addFiles(event.dataTransfer.files)
  }

  const handleDragEnd = () => {
    dragCounterRef.current = 0
    setIsDraggingOver(false)
  }

  const handleSend = useCallback(
    async (rawText: string) => {
      const text = rawText.trim()
      const readyFiles = stagedFiles.filter(
        (staged) => staged.status === 'ready' && staged.uploadedId,
      )
      if (
        (!text && readyFiles.length === 0) ||
        isStreaming ||
        isLoadingHistory ||
        stagedFiles.some((staged) => staged.status !== 'ready')
      ) {
        return
      }

      const filesToSend = [
        ...new Map(
          readyFiles.map((staged) => [
            staged.uploadedId as string,
            { id: staged.uploadedId as string, name: staged.name },
          ]),
        ).values(),
      ]

      const userMessage: ChatMessage = {
        id: createLocalId(),
        role: 'user',
        content: text,
        files: filesToSend.length > 0 ? filesToSend : undefined,
      }
      const assistantMessage: ChatMessage = {
        id: createLocalId(),
        role: 'assistant',
        content: '',
        progress: text ? 'Analisando pergunta' : 'Analisando arquivo',
        pending: true,
      }

      followReply.current = true
      setMessages((current) => [...current, userMessage, assistantMessage])
      setInput('')
      setAttachNotice(null)
      setIsAttachMenuOpen(false)
      setNotice(null)
      setIsStreaming(true)

      try {
        await streamAssistantReply(
          text,
          assistantMessage.id,
          filesToSend.map((file) => file.id),
        )

        clearFailedMessageDraft()
        clearStagedFiles()

        setMessages((current) =>
          current.map((message) => {
            if (message.id !== assistantMessage.id) return message
            if (!message.pending) return message
            return message.content
              ? { ...message, pending: false }
              : {
                  ...message,
                  pending: false,
                  error: true,
                  content:
                    'Não recebi uma resposta. Tente enviar a mensagem novamente.',
                }
          }),
        )
      } catch (error) {
        if (abortControllerRef.current?.signal.aborted) {
          setMessages((current) =>
            current.map((message) =>
              message.id === assistantMessage.id
                ? { ...message, pending: false, content: message.content || 'Resposta interrompida.' }
                : message,
            ),
          )
          return
        }

        if (
          error instanceof ApiError &&
          error.status === TITLE_GENERATION_FAILED_STATUS
        ) {
          saveFailedMessageDraft({
            chatId: chatIdRef.current,
            text,
            failedAt: Date.now(),
          })
        }

        const isInvalidMessage =
          error instanceof ApiError && error.status === INVALID_MESSAGE_STATUS

        markAssistantMessageAsError(
          assistantMessage.id,
          isInvalidMessage
            ? 'Sua mensagem não foi aceita. Confira se ela tem no máximo 8.000 caracteres e envie de novo.'
            : 'Não foi possível enviar sua mensagem. Verifique se a API está no ar e tente novamente.',
        )
      } finally {
        setIsStreaming(false)
        abortControllerRef.current = null
        void refreshChats()
        textareaRef.current?.focus()
      }
    },
    [
      clearStagedFiles,
      isLoadingHistory,
      isStreaming,
      markAssistantMessageAsError,
      refreshChats,
      stagedFiles,
      streamAssistantReply,
    ],
  )

  const closeSidebarOnMobile = useCallback(() => {
    if (window.innerWidth <= 860) {
      setQuery(null)
      setIsSidebarOpen(false)
    }
  }, [])

  const handleNewChat = useCallback(() => {
    if (isStreaming || isLoadingHistory) return

    setQuery(null)
    closeSidebarOnMobile()

    // Já está numa conversa vazia (criada ou ainda não criada): reaproveita.
    if (messages.length === 0) {
      textareaRef.current?.focus()
      return
    }

    // Nada é persistido ainda: o chat só nasce no backend quando a primeira
    // mensagem for enviada e o título for gerado.
    loadSeqRef.current += 1
    chatIdRef.current = null
    setActiveChatId(null)
    localStorage.removeItem(CHAT_ID_STORAGE_KEY)
    setMessages([])
    setInput('')
    setNotice(null)
    clearStagedFiles()
    setIsLoadingHistory(false)

    const failedDraft = readFailedMessageDraft()
    if (failedDraft?.chatId === null) {
      setInput(failedDraft.text)
    }

    textareaRef.current?.focus()
  }, [
    clearStagedFiles,
    closeSidebarOnMobile,
    isLoadingHistory,
    isStreaming,
    messages.length,
  ])

  const handleOpenChat = useCallback(
    async (chatId: string) => {
      closeSidebarOnMobile()

      if (isStreaming || isLoadingHistory) return
      if (chatId === activeChatId && messages.length > 0) {
        textareaRef.current?.focus()
        return
      }

      try {
        await loadChatById(chatId)
      } catch {
        setNotice(
          'Não foi possível carregar essa conversa. Verifique se a API está no ar e tente novamente.',
        )
      }
      textareaRef.current?.focus()
    },
    [
      activeChatId,
      closeSidebarOnMobile,
      isLoadingHistory,
      isStreaming,
      loadChatById,
      messages.length,
    ],
  )

  const handleSubmit = (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault()
    void handleSend(input)
  }

  const handleKeyDown = (event: KeyboardEvent<HTMLTextAreaElement>) => {
    if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
      event.preventDefault()
      void handleSend(input)
    }
  }

  const activeChat = chats.find((chat) => chat.chatId === activeChatId)
  const isEmpty = messages.length === 0
  const search = (query ?? '').trim().toLocaleLowerCase('pt-BR')
  const visibleChats = chats.filter((chat) =>
    chatTitle(chat).toLocaleLowerCase('pt-BR').includes(search),
  )

  const readyStagedFiles = stagedFiles.filter(
    (staged) => staged.status === 'ready',
  )
  const canSend =
    Boolean(input.trim() || readyStagedFiles.length > 0) &&
    stagedFiles.every((staged) => staged.status === 'ready') &&
    !isStreaming &&
    !isLoadingHistory

  const attachmentControl = (
    <div ref={attachMenuRef} onBlur={(event) => {
      if (!event.currentTarget.contains(event.relatedTarget)) setIsAttachMenuOpen(false)
    }}>
      <button
        type="button"
        className="attach"
        onClick={() => setIsAttachMenuOpen((open) => !open)}
        disabled={isComposerBlocked}
        aria-haspopup="menu"
        aria-expanded={isAttachMenuOpen}
        aria-label="Anexar arquivos"
        title="Anexar arquivos"
      >
        <PlusIcon
          className={`transition-transform duration-200 ease-[ease] motion-reduce:transition-none ${isAttachMenuOpen ? 'rotate-45' : ''}`}
        />
      </button>
      {isAttachMenuOpen && (
        <div
          className="attach-menu animate-attach-menu-in motion-reduce:animate-none"
          role="menu"
          aria-label="Ações de anexo"
        >
          <button
            type="button"
            role="menuitem"
            aria-description="PDF ou planilha (.xlsx) de até 20 MB"
            title="PDF ou planilha (.xlsx) de até 20 MB"
            onClick={openFilePicker}
          >
            <PaperclipIcon />
            Adicionar arquivos
          </button>
        </div>
      )}
    </div>
  )

  return (
    <div
      className="workspace"
      onDragEnter={handleDragEnter}
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
      onDragEnd={handleDragEnd}
    >
      <aside
        className="sidebar"
        hidden={!isSidebarOpen}
        aria-label="Conversas"
        onKeyDown={(event) => {
          if (event.key !== 'Escape' || event.nativeEvent.isComposing) return
          if (isSearchOpen) {
            event.preventDefault()
            closeSearch()
          } else if (mobile) closeSidebar()
        }}
      >
        <div className="flex items-center justify-between px-1.5">
          <Brand />
          <button
            ref={searchToggleRef}
            type="button"
            className={`ml-auto ${iconButtonClasses}`}
            aria-label="Buscar conversas"
            title={isSearchOpen ? 'Fechar busca' : 'Buscar conversas'}
            aria-expanded={isSearchOpen}
            aria-controls={isSearchOpen ? 'history-search' : undefined}
            onClick={() => isSearchOpen ? closeSearch() : setQuery('')}
          >
            <LineIcon path="M16.5 16.5 21 21M18 10.5a7.5 7.5 0 1 1-15 0 7.5 7.5 0 1 1 15 0Z" />
          </button>
          <button
            ref={sidebarCloseRef}
            type="button"
            className={iconButtonClasses}
            onClick={closeSidebar}
            aria-label="Fechar barra lateral"
            title="Fechar barra lateral"
          >
            <PanelIcon />
          </button>
        </div>

        <button type="button" className="new-chat" onClick={handleNewChat} disabled={isComposerBlocked}>
          <NewChatIcon />
          Novo chat
        </button>

        {isSearchOpen && (
          <div className="search" id="history-search" role="search">
            <input
              ref={searchInputRef}
              autoFocus
              type="search"
              aria-label="Buscar conversas"
              placeholder="Buscar conversas"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
            />
            <button
              type="button"
              className={iconButtonClasses}
              aria-label={query ? 'Limpar busca' : 'Fechar busca'}
              title={query ? 'Limpar busca' : 'Fechar busca'}
              onClick={() => {
                if (!query) return closeSearch()
                setQuery('')
                searchInputRef.current?.focus()
              }}
            >
              <CloseIcon />
            </button>
          </div>
        )}

        <div className="mt-7 flex min-h-0 flex-1 flex-col">
          <h2 className="px-3 pb-2 text-[0.8125rem] font-semibold text-[#8fa6ba]">
            {search ? 'Resultados' : 'Recentes'}
          </h2>
          <nav className="min-h-0 flex-1 overflow-y-auto" aria-label="Conversas anteriores">
            {isLoadingChats && chats.length === 0 ? (
              <p className="m-0 px-3 py-2 text-[13px] leading-[1.5] text-[#8fa6ba]">
                <TaskStatus>Carregando conversas…</TaskStatus>
              </p>
            ) : chats.length === 0 ? (
              <>
                <p className="m-0 px-3 py-2 text-[13px] leading-[1.5] text-[#8fa6ba]">
                  {chatsError ??
                    'Nenhuma conversa ainda. Envie uma mensagem para começar.'}
                </p>
                {chatsError && (
                  <button
                    type="button"
                    className={`mx-3 mt-1 mb-0 cursor-pointer border-0 bg-transparent px-0.5 py-1 text-[13px] text-[#67e8f9] underline underline-offset-[3px] ${focusRingClasses}`}
                    onClick={() => {
                      setIsLoadingChats(true)
                      void refreshChats().finally(() =>
                        setIsLoadingChats(false),
                      )
                    }}
                  >
                    Tentar de novo
                  </button>
                )}
              </>
            ) : (
              <>
                {visibleChats.length === 0 && (
                  <p className="px-3 py-2 text-sm text-[#9db8cc]" role="status">
                    Nenhuma conversa encontrada.
                  </p>
                )}
                <ul>
                  {visibleChats.map((chat) => (
                    <li key={chat.chatId}>
                      <button
                        type="button"
                        className="history-item"
                        onClick={() => void handleOpenChat(chat.chatId)}
                        disabled={isComposerBlocked}
                        aria-current={chat.chatId === activeChatId || undefined}
                        title={chatTitle(chat)}
                      >
                        {chatTitle(chat)}
                      </button>
                    </li>
                  ))}
                </ul>
                {chatsError && (
                  <p className="m-0 px-3 py-2 text-[13px] leading-[1.5] text-[#fda4af]">
                    {chatsError}
                  </p>
                )}
              </>
            )}
          </nav>
        </div>
      </aside>

      {mobile && isSidebarOpen && (
        <button
          type="button"
          className="fixed inset-0 z-30 bg-[rgba(2,8,14,0.62)]"
          aria-label="Fechar barra lateral"
          tabIndex={-1}
          onClick={closeSidebar}
        />
      )}

      <main className={isEmpty ? 'chat welcome' : 'chat'} inert={mobile && isSidebarOpen}>
        {(!isSidebarOpen || activeChat) && (
          <header className="chat-header">
            {!isSidebarOpen && (
              <button
                ref={sidebarToggleRef}
                type="button"
                className={iconButtonClasses}
                onClick={() => setIsSidebarOpen(true)}
                aria-expanded={false}
                aria-label="Abrir barra lateral"
              >
                {mobile ? <MenuIcon /> : <PanelIcon />}
              </button>
            )}
            {activeChat && (
              <h1 className="truncate text-base font-semibold">{chatTitle(activeChat)}</h1>
            )}
            {!isSidebarOpen && (
              <button
                type="button"
                className={`ml-auto ${iconButtonClasses}`}
                onClick={handleNewChat}
                disabled={isComposerBlocked}
                aria-label="Novo chat"
                title="Novo chat"
              >
                <NewChatIcon />
              </button>
            )}
          </header>
        )}

        {!isEmpty && (
          <div
            className="thread"
            ref={threadRef}
            onScroll={(event) => {
              const { scrollHeight, scrollTop, clientHeight } = event.currentTarget
              followReply.current = scrollHeight - scrollTop - clientHeight < 48
            }}
          >
            <div className="column messages">
              {messages.map((message) =>
                message.role === 'user' ? (
                  <div key={message.id} className="flex w-full justify-end">
                    <div className="user-message">
                      {message.files && message.files.length > 0 && (
                        <ul
                          className={`mt-0 list-none p-0 [&>li+li]:mt-1.5 ${message.content ? 'mb-2' : 'mb-0'}`}
                        >
                          {message.files.map((file) => (
                            <li
                              key={file.id}
                              className="flex items-center gap-2 rounded-lg border border-[rgba(103,232,249,0.22)] bg-[rgba(103,232,249,0.08)] px-2.5 py-1.5 text-[13px] leading-[1.4] text-[#a5f3fc]"
                            >
                              <FileIcon />
                              <span className="[overflow-wrap:anywhere]">
                                {file.name}
                              </span>
                            </li>
                          ))}
                        </ul>
                      )}
                      {message.content}
                    </div>
                  </div>
                ) : (
                  <div
                    key={message.id}
                    className="flex w-full justify-start"
                  >
                    <AssistantMessage message={message} />
                  </div>
                ),
              )}
            </div>
          </div>
        )}

        <div ref={composerAreaRef} className="composer-area">
          <div className="column">
            {isEmpty && (
              <div className="intro">
                {isLoadingHistory ? (
                  <TaskStatus>Carregando conversa…</TaskStatus>
                ) : (
                  <h1>Como posso ajudar?</h1>
                )}
              </div>
            )}

            {notice && (
              <p className="mb-3 text-sm text-[#fda4af]" role="status">{notice}</p>
            )}

            <form className="composer" onSubmit={handleSubmit}>
              <input
                ref={fileInputRef}
                type="file"
                accept="application/pdf,.pdf,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,.xlsx"
                multiple
                hidden
                onChange={handleFileInputChange}
              />
              <div className="composer-notices">
                {attachNotice && (
                  <p
                    className="mt-0 mb-2.5 text-[13px] leading-[1.5] text-[#fda4af]"
                    role="status"
                  >
                    {attachNotice}
                  </p>
                )}

                {input.length >= MAX_MESSAGE_CHARACTERS && (
                  <p
                    className="mt-0 mb-2.5 text-[13px] leading-[1.5] text-[#fda4af]"
                    role="status"
                  >
                    A mensagem chegou ao limite de 8.000 caracteres. Se você colou
                    um texto maior, o final foi cortado.
                  </p>
                )}

                {stagedFiles.length > 0 && (
                  <ul
                    className="m-0 mb-2.5 flex list-none flex-wrap gap-2 p-0"
                    aria-label="Arquivos anexados"
                  >
                    {stagedFiles.map((staged) => {
                      const isStagedError = staged.status === 'error'
                      return (
                        <li
                          key={staged.localId}
                          className={`flex max-w-[min(100%,320px)] items-center gap-2 rounded-[10px] border bg-[#123043] py-[7px] pr-2 pl-2.5 text-[13px] leading-[1.4] text-[#dbe7f0] [&_svg]:flex-none ${
                            isStagedError
                              ? 'border-[rgba(253,164,175,0.45)] [&_svg]:text-[#fda4af]'
                              : 'border-[rgba(56,189,248,0.28)] [&_svg]:text-[#67e8f9]'
                          }`}
                          title={
                            isStagedError ? staged.errorMessage : undefined
                          }
                        >
                          <FileIcon />
                          <div className="min-w-0">
                            <div className="truncate" title={staged.name}>{staged.name}</div>
                            <div className={`text-xs [overflow-wrap:anywhere] ${isStagedError ? 'text-[#fda4af]' : 'text-[#9db8cc]'}`}>
                              {staged.status === 'uploading'
                                ? <TaskStatus>Enviando…</TaskStatus>
                                : isStagedError
                                  ? (staged.errorMessage ?? 'Erro ao enviar')
                                  : staged.type === 'COST_SHEET'
                                    ? `${formatFileSize(staged.file.size)} • Planilha de custos`
                                    : `${formatFileSize(staged.file.size)}${staged.pageCount ? ` • ${staged.pageCount} ${staged.pageCount === 1 ? 'pág.' : 'págs.'}` : ''}`}
                            </div>
                          </div>
                          {isStagedError && (
                            <button
                              type="button"
                              className={stagedFileActionClasses}
                              onClick={() => retryStagedFile(staged.localId)}
                              disabled={isComposerBlocked}
                              aria-label={`Tentar enviar ${staged.name} de novo`}
                            >
                              <RetryIcon />
                            </button>
                          )}
                          <button
                            type="button"
                            className={stagedFileActionClasses}
                            onClick={() => removeStagedFile(staged.localId)}
                            disabled={isComposerBlocked}
                            aria-label={`Remover ${staged.name}`}
                          >
                            <CloseIcon />
                          </button>
                        </li>
                      )
                    })}
                  </ul>
                )}

              </div>
              {attachmentControl}
              <label htmlFor="chat-input" className="sr-only">
                Escreva sua mensagem
              </label>
              <textarea
                ref={textareaRef}
                id="chat-input"
                value={input}
                onChange={(event) => setInput(event.target.value)}
                onKeyDown={handleKeyDown}
                placeholder={mobile
                  ? 'Faça uma pergunta…'
                  : isEmpty
                    ? 'Pergunte sobre uma licitação ou anexe um edital…'
                    : 'Escreva sua mensagem…'}
                maxLength={MAX_MESSAGE_CHARACTERS}
                rows={1}
                disabled={isLoadingHistory}
                autoComplete="off"
              />
              {isStreaming ? (
                <button type="button" className="send" aria-label="Interromper resposta"
                  onClick={() => abortControllerRef.current?.abort()}>
                  <span className="size-3.5 rounded-xs bg-current" />
                </button>
              ) : (
                <button type="submit" className="send" aria-label="Enviar mensagem" disabled={!canSend}>
                  <LineIcon path="M12 20V4m-7 7 7-7 7 7" />
                </button>
              )}
            </form>

            {isEmpty && (
              <div className={`suggestions ${input.trim() || isLoadingHistory ? 'invisible' : ''}`}>
                {suggestions.map(({ label, prompt, icon }) => (
                  <button
                    type="button"
                    key={label}
                    onClick={() => {
                      setInput(prompt)
                      textareaRef.current?.focus()
                    }}
                  >
                    <LineIcon path={icon} />
                    {label}
                  </button>
                ))}
              </div>
            )}
          </div>
        </div>
        <footer>O chatbot pode cometer erros. Verifique informações importantes.</footer>
      </main>

      {isDraggingOver && (
        <div
          className="pointer-events-none absolute inset-3 z-[60] flex flex-col items-center justify-center gap-2 rounded-2xl border-2 border-dashed border-[rgba(103,232,249,0.75)] bg-[rgba(6,20,32,0.82)] p-6 text-center text-[#a5f3fc]"
          aria-hidden="true"
        >
          <UploadIcon />
          <p className="m-0 text-[17px] font-semibold text-[#eaf5fb]">
            Solte os arquivos para adicionar
          </p>
          <p className="m-0 text-[13px] text-[#8fa6ba]">
            Apenas PDFs ou planilhas (.xlsx) de até 20 MB
          </p>
        </div>
      )}
    </div>
  )
}

export default App
