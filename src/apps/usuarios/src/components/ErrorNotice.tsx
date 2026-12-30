import { Icon } from './Icon'

export function ErrorNotice({ message }: { message?: string }) {
  if (!message) return null
  return (
    <p className="error" role="alert">
      <Icon name="alert" />
      {message}
    </p>
  )
}
