import { useSearchParams } from 'react-router-dom'
import ChatPanel from '../../mate/ChatPanel'

export default function ChatPage() {
  const [params] = useSearchParams()
  return (
    <div className="chalk-panel -mb-12 flex h-[calc(100dvh-10rem)] min-h-96 flex-col overflow-hidden md:mb-0 md:h-[calc(100dvh-5.5rem)]">
      <div className="border-b chalk-line px-5 py-4">
        <h1 className="font-hand text-3xl font-bold">Ask Mate</h1>
        <p className="hidden text-sm text-chalk-dim md:block">Ask in English, Hindi or Hinglish. Mate answers the same way. Numbers come from your imported data, so confirm on the official portal.</p>
      </div>
      <ChatPanel initialQuestion={params.get('q') ?? undefined} />
    </div>
  )
}
