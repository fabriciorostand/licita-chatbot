import {
  useCallback,
  useEffect,
  useRef,
  useState,
  type ChangeEvent,
  type DragEvent,
  type FormEvent,
  type KeyboardEvent,
} from 'react'
import ReactMarkdown from 'react-markdown'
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

const iconButtonClasses = `flex-none size-9 grid place-items-center p-0 border-0 rounded-lg bg-transparent text-[#9db8cc] cursor-pointer transition-[background-color,color] duration-200 ease-[ease] hover:bg-[rgba(56,189,248,0.12)] hover:text-[#eaf5fb] ${focusRingClasses}`

const stagedFileActionClasses = `flex-none size-[26px] grid place-items-center p-0 border-0 rounded-[7px] bg-transparent text-[#9db8cc] cursor-pointer transition-[background-color,color] duration-200 ease-[ease] enabled:hover:bg-[rgba(56,189,248,0.14)] enabled:hover:text-[#eaf5fb] disabled:opacity-40 disabled:cursor-not-allowed ${focusRingClasses}`

const scrollbarClasses =
  '[scrollbar-width:thin] [scrollbar-color:#1e4a5e_transparent] [&::-webkit-scrollbar]:w-2 [&::-webkit-scrollbar-thumb]:rounded-full [&::-webkit-scrollbar-thumb]:bg-[#1e4a5e] [&::-webkit-scrollbar-track]:bg-transparent'

const markdownClasses = [
  '[&>*:first-child]:mt-0 [&>*:last-child]:mb-0',
  '[&_p]:mt-0 [&_p]:mb-3',
  '[&_h1]:mt-5 [&_h1]:mb-2.5 [&_h1]:text-[24px] [&_h1]:leading-[1.3] [&_h1]:font-semibold [&_h1]:text-[#f0f7fc]',
  '[&_h2]:mt-5 [&_h2]:mb-2.5 [&_h2]:text-[21px] [&_h2]:leading-[1.3] [&_h2]:font-semibold [&_h2]:text-[#f0f7fc]',
  '[&_h3]:mt-5 [&_h3]:mb-2.5 [&_h3]:text-[18px] [&_h3]:leading-[1.3] [&_h3]:font-semibold [&_h3]:text-[#f0f7fc]',
  '[&_h4]:mt-5 [&_h4]:mb-2.5 [&_h4]:text-[16px] [&_h4]:leading-[1.3] [&_h4]:font-bold [&_h4]:text-[#f0f7fc]',
  '[&_ul]:mt-0 [&_ul]:mb-3 [&_ul]:pl-6 [&_ul]:list-disc [&_ul_ul]:list-[circle] [&_ul_ul_ul]:list-[square]',
  '[&_ol]:mt-0 [&_ol]:mb-3 [&_ol]:pl-6 [&_ol]:list-decimal',
  '[&_li]:my-1',
  '[&_li>p]:mb-1.5',
  '[&_a]:text-[#38bdf8] [&_a]:underline [&_a]:underline-offset-2',
  '[&_strong]:font-bold [&_strong]:text-[#f0f7fc]',
  '[&_blockquote]:mt-0 [&_blockquote]:mb-3 [&_blockquote]:pl-3.5 [&_blockquote]:border-l-[3px] [&_blockquote]:border-l-[rgba(34,211,238,0.45)] [&_blockquote]:text-[#a9c0d4]',
  '[&_code]:font-mono [&_code]:text-[0.88em] [&_code]:py-0.5 [&_code]:px-1.5 [&_code]:rounded-[4px] [&_code]:bg-[rgba(148,197,255,0.12)] [&_code]:text-[#bae6fd] [&_code]:[overflow-wrap:anywhere]',
  '[&_pre]:mt-0 [&_pre]:mb-3 [&_pre]:py-3.5 [&_pre]:px-4 [&_pre]:overflow-x-auto [&_pre]:border [&_pre]:border-[rgba(148,163,184,0.18)] [&_pre]:rounded-lg [&_pre]:bg-[#0a1f31]',
  '[&_pre_code]:p-0 [&_pre_code]:bg-transparent [&_pre_code]:text-[#dbe7f0] [&_pre_code]:[overflow-wrap:normal]',
  '[&_table]:block [&_table]:max-w-full [&_table]:mt-0 [&_table]:mb-3 [&_table]:overflow-x-auto [&_table]:border-collapse [&_table]:text-[14px]',
  '[&_th]:py-1.5 [&_th]:px-2.5 [&_th]:border [&_th]:border-[rgba(148,163,184,0.25)] [&_th]:text-left [&_th]:bg-[rgba(148,197,255,0.08)] [&_th]:font-bold [&_th]:text-[#f0f7fc]',
  '[&_td]:py-1.5 [&_td]:px-2.5 [&_td]:border [&_td]:border-[rgba(148,163,184,0.25)] [&_td]:text-left',
  '[&_hr]:my-4 [&_hr]:border-x-0 [&_hr]:border-b-0 [&_hr]:border-t [&_hr]:border-t-[rgba(148,163,184,0.25)]',
].join(' ')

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
  return chat.title?.trim() ?? ''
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

function SendIcon() {
  return (
    <svg
      viewBox="0 0 24 24"
      width="24"
      height="24"
      fill="currentColor"
      aria-hidden="true"
      focusable="false"
    >
      <path d="M3.4 20.4 21.85 12 3.4 3.6l-.01 6.53L14 12 3.39 13.87l.01 6.53Z" />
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
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      focusable="false"
    >
      <path d="M12 20h9" />
      <path d="M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4Z" />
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

function ProgressIndicator({
  progress,
  stacked,
}: {
  progress: string
  stacked: boolean
}) {
  return (
    <div
      className={`flex items-center gap-3 ${stacked ? 'mt-3' : ''}`}
      role="status"
    >
      <span
        className="inline-flex flex-none items-center gap-1.5 px-0.5 py-2"
        aria-hidden="true"
      >
        <span className="size-2 animate-typing-bounce rounded-full bg-[#67e8f9] motion-reduce:animate-none" />
        <span className="size-2 animate-typing-bounce rounded-full bg-[#67e8f9] [animation-delay:150ms] motion-reduce:animate-none" />
        <span className="size-2 animate-typing-bounce rounded-full bg-[#67e8f9] [animation-delay:300ms] motion-reduce:animate-none" />
      </span>
      <span
        key={progress}
        className="min-w-0 animate-progress-appear text-[15px] leading-[1.5] text-[#9db8cc] motion-reduce:animate-none"
      >
        {progress}
      </span>
    </div>
  )
}

function AssistantMessage({ message }: { message: ChatMessage }) {
  return (
    <div className="w-full max-w-full px-1 py-0.5 text-[16px] leading-[1.7] text-[#dbe7f0]">
      {message.content.trim() && (
        <div
          className={`${markdownClasses}${message.error ? ' text-[#fda4af]' : ''}`}
        >
          <ReactMarkdown remarkPlugins={[remarkGfm]} disallowedElements={['img', 'a']} unwrapDisallowed>
            {message.content}
          </ReactMarkdown>
        </div>
      )}

      {message.pending && message.progress && (
        <ProgressIndicator
          progress={message.progress}
          stacked={message.content.trim().length > 0}
        />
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
  const [isSidebarOpen, setIsSidebarOpen] = useState(
    () => typeof window === 'undefined' || window.innerWidth > 860,
  )
  const [stagedFiles, setStagedFiles] = useState<StagedFile[]>([])
  const [isAttachMenuOpen, setIsAttachMenuOpen] = useState(false)
  const [isDraggingOver, setIsDraggingOver] = useState(false)
  const [attachNotice, setAttachNotice] = useState<string | null>(null)

  const chatIdRef = useRef<string | null>(null)
  const loadSeqRef = useRef(0)
  const messagesEndRef = useRef<HTMLDivElement>(null)
  const textareaRef = useRef<HTMLTextAreaElement>(null)
  const abortControllerRef = useRef<AbortController | null>(null)
  const fileInputRef = useRef<HTMLInputElement>(null)
  const attachMenuRef = useRef<HTMLDivElement>(null)
  const uploadControllersRef = useRef(new Map<string, AbortController>())
  const dragCounterRef = useRef(0)

  const isComposerBlocked = isLoadingHistory || isStreaming

  const scrollToBottom = useCallback(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'auto', block: 'end' })
  }, [])

  useEffect(() => {
    scrollToBottom()
  }, [messages, isLoadingHistory, scrollToBottom])

  useEffect(() => {
    textareaRef.current?.focus()
  }, [])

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

  // Fecha o menu do botão + ao clicar fora ou apertar Escape. (Ele também
  // se fecha ao enviar a mensagem e ao trocar de conversa, que é quando o
  // compositor fica bloqueado.)
  useEffect(() => {
    if (!isAttachMenuOpen) return

    const handlePointerDown = (event: PointerEvent) => {
      if (
        attachMenuRef.current &&
        !attachMenuRef.current.contains(event.target as Node)
      ) {
        setIsAttachMenuOpen(false)
      }
    }
    const handleKeyDown = (event: { key: string }) => {
      if (event.key === 'Escape') setIsAttachMenuOpen(false)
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
  }, [input])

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
    if (window.innerWidth <= 860) setIsSidebarOpen(false)
  }, [])

  const handleNewChat = useCallback(() => {
    if (isStreaming || isLoadingHistory) return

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
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault()
      void handleSend(input)
    }
  }

  const activeChat = chats.find((chat) => chat.chatId === activeChatId)

  const readyStagedFiles = stagedFiles.filter(
    (staged) => staged.status === 'ready',
  )
  const canSend =
    Boolean(input.trim() || readyStagedFiles.length > 0) &&
    stagedFiles.every((staged) => staged.status === 'ready') &&
    !isStreaming &&
    !isLoadingHistory

  return (
    <div
      className="relative flex h-dvh flex-row text-[#e6eef5] [background:radial-gradient(ellipse_85%_45%_at_68%_-8%,rgba(20,95,118,0.55),transparent_62%),radial-gradient(ellipse_55%_35%_at_15%_-6%,rgba(22,76,102,0.35),transparent_65%),linear-gradient(180deg,#0d2735_0%,#081a29_38%,#061422_100%)]"
      onDragEnter={handleDragEnter}
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
      onDragEnd={handleDragEnd}
    >
      <aside
        className={`min-h-0 w-[280px] flex-none flex-col border-r border-[rgba(45,180,210,0.25)] bg-[linear-gradient(180deg,#0a1f31_0%,#061422_100%)] px-3 py-3.5 max-[860px]:fixed max-[860px]:inset-y-0 max-[860px]:left-0 max-[860px]:z-40 max-[860px]:w-[min(85vw,300px)] max-[860px]:shadow-[12px_0_32px_rgba(0,0,0,0.45)] max-[860px]:transition-transform max-[860px]:duration-200 max-[860px]:ease-[ease] ${
          isSidebarOpen
            ? 'flex max-[860px]:translate-x-0'
            : 'hidden max-[860px]:flex max-[860px]:translate-x-[-105%]'
        }`}
        aria-label="Conversas"
      >
        <div className="flex items-center justify-between gap-2 px-1 pt-0.5 pb-3">
          <span className="text-[17px] font-semibold tracking-[-0.01em] text-[#e8f2f8]">
            Licitai
          </span>
          <button
            type="button"
            className={iconButtonClasses}
            onClick={() => setIsSidebarOpen(false)}
            aria-label="Fechar barra lateral"
          >
            <PanelIcon />
          </button>
        </div>

        <button
          type="button"
          className={`flex w-full items-center gap-2.5 rounded-lg border-0 bg-transparent px-3 py-2.5 text-left text-[15px] text-[#dbe7f0] cursor-pointer transition-[background-color] duration-200 ease-[ease] enabled:hover:bg-[rgba(56,189,248,0.12)] disabled:opacity-[0.55] disabled:cursor-not-allowed ${focusRingClasses}`}
          onClick={handleNewChat}
          disabled={isStreaming || isLoadingHistory}
        >
          <NewChatIcon />
          <span>Novo chat</span>
        </button>

        <div className="mt-[18px] flex min-h-0 flex-1 flex-col">
          <h2 className="m-0 px-3 pb-2 text-[12px] font-semibold text-[#8fa6ba]">
            Recentes
          </h2>
          <nav
            className={`min-h-0 flex-1 overflow-y-auto ${scrollbarClasses}`}
            aria-label="Conversas anteriores"
          >
            {isLoadingChats && chats.length === 0 ? (
              <p className="m-0 px-3 py-2 text-[13px] leading-[1.5] text-[#8fa6ba]">
                Carregando conversas…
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
                <ul className="m-0 list-none p-0">
                  {chats.map((chat) => (
                    <li key={chat.chatId}>
                      <button
                        type="button"
                        className={`block w-full cursor-pointer rounded-lg border-0 px-3 py-[9px] text-left text-[14px] transition-[background-color] duration-200 ease-[ease] enabled:hover:bg-[rgba(56,189,248,0.1)] disabled:cursor-not-allowed ${
                          chat.chatId === activeChatId
                            ? 'bg-[#123043] text-[#f0f7fc]'
                            : 'bg-transparent text-[#c8d9e6]'
                        } ${focusRingClasses}`}
                        onClick={() => void handleOpenChat(chat.chatId)}
                        disabled={isStreaming || isLoadingHistory}
                        aria-current={
                          chat.chatId === activeChatId ? 'true' : undefined
                        }
                        aria-label={
                          chatTitle(chat) ? undefined : 'Conversa sem título'
                        }
                        title={chatTitle(chat) || undefined}
                      >
                        <span className="block truncate">
                          {chatTitle(chat)}
                        </span>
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

      {isSidebarOpen && (
        <button
          type="button"
          className="hidden max-[860px]:block max-[860px]:fixed max-[860px]:inset-0 max-[860px]:z-30 max-[860px]:border-0 max-[860px]:bg-[rgba(2,8,14,0.62)] max-[860px]:p-0 max-[860px]:cursor-pointer"
          aria-label="Fechar barra lateral"
          onClick={() => setIsSidebarOpen(false)}
        />
      )}

      <div className="flex min-h-0 min-w-0 flex-1 flex-col">
        <header className="flex flex-none items-center gap-2.5 border-b border-[rgba(45,180,200,0.25)] bg-[rgba(6,18,30,0.35)] px-4 py-2.5">
          <button
            type="button"
            className={iconButtonClasses}
            onClick={() => setIsSidebarOpen((open) => !open)}
            aria-expanded={isSidebarOpen}
            aria-label={
              isSidebarOpen ? 'Fechar barra lateral' : 'Abrir barra lateral'
            }
          >
            <MenuIcon />
          </button>
          <span className="min-w-0 truncate text-[15px] font-semibold text-[#e8f2f8]">
            {activeChat && chatTitle(activeChat)
              ? chatTitle(activeChat)
              : 'Licitai'}
          </span>
        </header>

        <main className="flex min-h-0 flex-1">
          <div className={`flex-1 overflow-y-auto ${scrollbarClasses}`}>
            <div className="mx-auto flex min-h-full w-full max-w-[880px] flex-col gap-7 px-6 pt-12 pb-9 max-[640px]:gap-[22px] max-[640px]:px-4 max-[640px]:pt-7 max-[640px]:pb-6">
              {messages.length === 0 ? (
                <div className="flex flex-1 flex-col items-center justify-center py-6 text-center">
                  <h1 className="m-0 text-[clamp(26px,4vw,38px)] font-semibold tracking-[-0.02em] text-[#e8f2f8]">
                    Como posso ajudar?
                  </h1>
                  {isLoadingHistory && (
                    <p className="mt-4 text-[14px] text-[#8fa6ba]">
                      Carregando conversa…
                    </p>
                  )}
                </div>
              ) : (
                messages.map((message) =>
                  message.role === 'user' ? (
                    <div key={message.id} className="flex w-full justify-end">
                      <div className="max-w-[min(75%,640px)] rounded-[16px_16px_6px_16px] border border-[rgba(56,189,248,0.3)] bg-[#123043] px-4 py-3 text-[16px] leading-[1.55] whitespace-pre-wrap text-[#eaf5fb] [overflow-wrap:anywhere] max-[640px]:max-w-[88%]">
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
                )
              )}
              <div ref={messagesEndRef} />
            </div>
          </div>
        </main>

        <footer className="flex-none border-t border-[rgba(45,180,200,0.5)] bg-[rgba(6,18,30,0.72)] px-6 pt-[18px] pb-3.5 max-[640px]:px-3 max-[640px]:pt-3.5 max-[640px]:pb-2.5">
          <div className="mx-auto w-full max-w-[880px]">
            {notice && messages.length > 0 && (
              <p
                className="mx-0.5 mt-3 mb-0 text-[13px] leading-[1.5] text-[#fda4af] max-[640px]:text-[12px]"
                role="status"
              >
                {notice}
              </p>
            )}

            <form
              className="flex items-center gap-2.5 max-[640px]:gap-1.5"
              onSubmit={handleSubmit}
            >
              <input
                ref={fileInputRef}
                type="file"
                accept="application/pdf,.pdf,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,.xlsx"
                multiple
                hidden
                onChange={handleFileInputChange}
              />
              <div className="min-w-0 flex-1 rounded-lg border border-[rgba(34,180,210,0.65)] bg-[#081826] p-3 transition-[border-color,box-shadow] duration-200 ease-[ease] focus-within:border-[rgba(103,232,249,0.9)] focus-within:shadow-[0_0_0_3px_rgba(34,211,238,0.14)] max-[640px]:px-3.5 max-[640px]:py-3">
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
                          className={`flex max-w-full items-center gap-2 rounded-[10px] border bg-[#123043] py-[7px] pr-2 pl-2.5 text-[13px] leading-[1.4] text-[#dbe7f0] [&_svg]:flex-none ${
                            isStagedError
                              ? 'border-[rgba(253,164,175,0.45)] [&_svg]:text-[#fda4af]'
                              : 'border-[rgba(56,189,248,0.28)] [&_svg]:text-[#67e8f9]'
                          }`}
                          title={
                            isStagedError ? staged.errorMessage : undefined
                          }
                        >
                          {staged.status === 'uploading' ? (
                            <span
                              className="size-3.5 flex-none animate-staged-spin rounded-full border-2 border-[rgba(103,232,249,0.25)] border-t-[#67e8f9] motion-reduce:animate-none"
                              aria-hidden="true"
                            />
                          ) : (
                            <FileIcon />
                          )}
                          <span className="max-w-[180px] truncate max-[640px]:max-w-[120px]">
                            {staged.name}
                          </span>
                          <span
                            className={`flex-none text-[12px] whitespace-nowrap ${
                              isStagedError
                                ? 'max-w-[220px] overflow-hidden text-ellipsis text-[#fda4af]'
                                : 'text-[#8fa6ba]'
                            }`}
                          >
                            {staged.status === 'uploading'
                              ? 'Enviando…'
                              : isStagedError
                                ? (staged.errorMessage ?? 'Erro ao enviar')
                                : staged.type === 'COST_SHEET'
                                  ? `${formatFileSize(staged.file.size)} • Planilha de custos`
                                  : `${formatFileSize(staged.file.size)}${staged.pageCount ? ` • ${staged.pageCount} ${staged.pageCount === 1 ? 'pág.' : 'págs.'}` : ''}`}
                          </span>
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

                <div className="flex items-start gap-2">
                  <div className="relative flex-none" ref={attachMenuRef}>
                    <button
                      type="button"
                      className={`grid size-9 place-items-center rounded-full border border-[rgba(56,189,248,0.35)] bg-[rgba(56,189,248,0.06)] p-0 text-[#67e8f9] cursor-pointer transition-[background-color,color,opacity] duration-200 ease-[ease] enabled:hover:bg-[rgba(56,189,248,0.16)] enabled:hover:text-[#a5f3fc] disabled:opacity-40 disabled:cursor-not-allowed ${focusRingClasses}`}
                      onClick={() => setIsAttachMenuOpen((open) => !open)}
                      disabled={isComposerBlocked}
                      aria-haspopup="menu"
                      aria-expanded={isAttachMenuOpen}
                      aria-label="Adicionar arquivos"
                    >
                      <PlusIcon
                        className={`transition-transform duration-200 ease-[ease] motion-reduce:transition-none ${isAttachMenuOpen ? 'rotate-45' : ''}`}
                      />
                    </button>
                    {isAttachMenuOpen && (
                      <div
                        className="absolute bottom-[calc(100%_+_10px)] left-0 z-40 min-w-[214px] animate-attach-menu-in rounded-xl border border-[rgba(45,180,210,0.35)] bg-[#0a1f31] p-1.5 shadow-[0_16px_40px_rgba(0,0,0,0.5)] motion-reduce:animate-none"
                        role="menu"
                        aria-label="Ações de anexo"
                      >
                        <button
                          type="button"
                          className={`flex w-full items-center gap-2.5 rounded-lg border-0 bg-transparent px-2.5 py-[9px] text-left text-[14px] text-[#dbe7f0] cursor-pointer transition-[background-color] duration-200 ease-[ease] hover:bg-[rgba(56,189,248,0.12)] [&_svg]:flex-none [&_svg]:text-[#67e8f9] ${focusRingClasses}`}
                          role="menuitem"
                          onClick={openFilePicker}
                        >
                          <PaperclipIcon />
                          <span className="flex flex-col gap-px">
                            <span>Adicionar arquivos</span>
                            <span className="text-[12px] text-[#8fa6ba]">
                              PDF ou planilha (.xlsx) de até 20 MB
                            </span>
                          </span>
                        </button>
                      </div>
                    )}
                  </div>

                  <label htmlFor="chat-input" className="sr-only">
                    Escreva sua mensagem
                  </label>
                  <textarea
                    ref={textareaRef}
                    id="chat-input"
                    className="m-0 block max-h-[200px] min-h-9 w-full min-w-0 flex-1 resize-none overflow-y-auto border-0 bg-transparent px-0.5 py-1.5 text-[16px] leading-[1.5] text-[#eaf5fb] outline-none placeholder:text-[#71869b] disabled:opacity-[0.6]"
                    value={input}
                    onChange={(event) => setInput(event.target.value)}
                    onKeyDown={handleKeyDown}
                    placeholder="Escreva sua mensagem..."
                    maxLength={MAX_MESSAGE_CHARACTERS}
                    rows={1}
                    disabled={isLoadingHistory}
                    autoComplete="off"
                  />
                </div>
              </div>

              <button
                type="submit"
                className={`grid size-11 flex-none place-items-center rounded-lg border-0 bg-transparent p-0 text-[#22d3ee] cursor-pointer transition-[color,opacity,transform,translate] duration-200 ease-[ease] enabled:hover:translate-x-0.5 enabled:hover:text-[#67e8f9] disabled:opacity-30 disabled:cursor-not-allowed max-[640px]:size-10 ${focusRingClasses}`}
                aria-label="Enviar mensagem"
                disabled={!canSend}
              >
                <SendIcon />
              </button>
            </form>

            <p className="mx-0.5 mt-3 mb-0 text-[13px] leading-[1.5] text-[#93a9bd] max-[640px]:text-[12px]">
              <span className="mr-1.5" aria-hidden="true">
                •
              </span>{' '}
              O chatbot pode cometer erros. Verifique informações importantes.
            </p>

            {notice && messages.length === 0 && (
              <p
                className="mx-0.5 mt-3 mb-0 text-[13px] leading-[1.5] text-[#fda4af] max-[640px]:text-[12px]"
                role="status"
              >
                {notice}
              </p>
            )}
          </div>
        </footer>
      </div>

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
