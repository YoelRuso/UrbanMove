import { Icon, type IconName } from './Icon'

interface Props {
  icon: IconName
  message: string
  onBrowse?: () => void
}

export function Empty({ icon, message, onBrowse }: Props) {
  return (
    <div className="empty">
      <span className="symbol">
        <Icon name={icon} />
      </span>
      <p>{message}</p>
      {onBrowse && (
        <button className="primary" onClick={onBrowse}>
          Buscar un vehículo
        </button>
      )}
    </div>
  )
}
