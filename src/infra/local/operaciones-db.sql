-- Una base de datos y un usuario por servicio (docs/10-equipo/acuerdos.md). Contraseñas solo para desarrollo local.
-- PostgreSQL ejecuta este fichero una sola vez, al crear el volumen.

CREATE ROLE identidad LOGIN PASSWORD 'identidad';
CREATE DATABASE identidad OWNER identidad;
REVOKE CONNECT ON DATABASE identidad FROM PUBLIC;

CREATE ROLE adquisiciones LOGIN PASSWORD 'adquisiciones';
CREATE DATABASE adquisiciones OWNER adquisiciones;
REVOKE CONNECT ON DATABASE adquisiciones FROM PUBLIC;

CREATE ROLE mantenimiento LOGIN PASSWORD 'mantenimiento';
CREATE DATABASE mantenimiento OWNER mantenimiento;
REVOKE CONNECT ON DATABASE mantenimiento FROM PUBLIC;

CREATE ROLE recolocacion LOGIN PASSWORD 'recolocacion';
CREATE DATABASE recolocacion OWNER recolocacion;
REVOKE CONNECT ON DATABASE recolocacion FROM PUBLIC;

CREATE ROLE incidencias LOGIN PASSWORD 'incidencias';
CREATE DATABASE incidencias OWNER incidencias;
REVOKE CONNECT ON DATABASE incidencias FROM PUBLIC;

CREATE ROLE inventario LOGIN PASSWORD 'inventario';
CREATE DATABASE inventario OWNER inventario;
REVOKE CONNECT ON DATABASE inventario FROM PUBLIC;

CREATE ROLE disponibilidad LOGIN PASSWORD 'disponibilidad';
CREATE DATABASE disponibilidad OWNER disponibilidad;
REVOKE CONNECT ON DATABASE disponibilidad FROM PUBLIC;
