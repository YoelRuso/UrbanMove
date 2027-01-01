-- Cuándo ocurrió lo que provocó el último VehicleBatteryLow. SQS no garantiza el orden: con esta fecha se sabe
-- si una MaintenanceOrderCancelled es de la orden que abrió ese aviso o de una anterior que llega tarde.
ALTER TABLE resource ADD COLUMN low_battery_at TIMESTAMPTZ;
