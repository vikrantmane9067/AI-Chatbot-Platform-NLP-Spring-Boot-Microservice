import ReactMarkdown from 'react-markdown'

/**
 * MessageBubble — renders a single conversation turn.
 *
 * Props:
 *   message: { id, role, content, intent, entities, timestamp }
 */
export default function MessageBubble({ message }) {
  const isUser = message.role === 'user'
  const isBot  = message.role === 'bot'

  const formattedTime = message.timestamp
    ? new Date(message.timestamp).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
    : ''

  return (
    <div
      className={`flex items-end gap-3 animate-slide-up ${isUser ? 'flex-row-reverse' : 'flex-row'}`}
    >
      {/* Avatar */}
      <div className={`
        flex-shrink-0 w-8 h-8 rounded-full flex items-center justify-center text-sm font-bold
        ${isUser
          ? 'bg-gradient-to-br from-indigo-500 to-violet-600 text-white'
          : 'bg-gradient-to-br from-brand-700 to-brand-900 text-brand-300 border border-brand-500/30'}
      `}>
        {isUser ? '👤' : '🤖'}
      </div>

      {/* Bubble */}
      <div className={`
        max-w-[75%] lg:max-w-[65%] flex flex-col
        ${isUser ? 'items-end' : 'items-start'}
      `}>
        <div className={`
          px-4 py-3 rounded-2xl text-sm leading-relaxed
          ${isUser
            ? 'bubble-user text-white rounded-br-sm'
            : 'bubble-bot text-gray-100 rounded-bl-sm'}
        `}>
          {isBot ? (
            <ReactMarkdown
              components={{
                p: ({ children }) => <p className="mb-0 last:mb-0">{children}</p>,
                strong: ({ children }) => <strong className="text-brand-300 font-semibold">{children}</strong>,
                li: ({ children }) => <li className="ml-4 list-disc">{children}</li>,
                ul: ({ children }) => <ul className="space-y-1 mt-1">{children}</ul>,
              }}
            >
              {message.content}
            </ReactMarkdown>
          ) : (
            <span>{message.content}</span>
          )}
        </div>

        {/* Footer: timestamp + intent badge */}
        <div className={`flex items-center gap-2 mt-1 px-1 ${isUser ? 'flex-row-reverse' : 'flex-row'}`}>
          <span className="text-xs text-gray-500">{formattedTime}</span>

          {isBot && message.intent && message.intent !== 'unknown' && (
            <span className="intent-badge">{message.intent}</span>
          )}

          {isBot && message.entities && message.entities.length > 0 && (
            <div className="flex gap-1">
              {message.entities.slice(0, 3).map((ent, i) => (
                <span key={i} className="intent-badge bg-violet-900/20 border-violet-500/30 text-violet-300">
                  {ent.text}
                </span>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  )
}
