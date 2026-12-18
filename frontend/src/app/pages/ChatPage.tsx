import { useSearchParams } from 'react-router-dom'
import ChatPanel from '../../mate/ChatPanel'

export default function ChatPage() {
  const [params] = useSearchParams()
  return (
    <div className="chalk-panel flex flex-col overflow-hidden">
      <div className="border-b chalk-line px-5 py-4">
        <h1 className="chalk-rough font-chalk text-3xl font-bold">Ask Mate</h1>
        <p className="text-sm text-chalk-dim">Numbers come from your own data, worked out in Java. Confirm on the official portal.</p>
      </div>
      <ChatPanel initialQuestion={params.get('q') ?? undefined} />
    </div>
  )
}
