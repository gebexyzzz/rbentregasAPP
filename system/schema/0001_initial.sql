PRAGMA foreign_keys = ON;
CREATE TABLE companies (id TEXT PRIMARY KEY, name TEXT NOT NULL UNIQUE, operation TEXT NOT NULL, default_cents INTEGER, fixed_delivery_address TEXT, fixed_lat REAL, fixed_lon REAL, active INTEGER NOT NULL DEFAULT 1);
CREATE TABLE users (id TEXT PRIMARY KEY, username TEXT NOT NULL UNIQUE, display_name TEXT NOT NULL, role TEXT NOT NULL CHECK(role IN ('admin','base','driver')), salt TEXT NOT NULL, password_hash TEXT NOT NULL, active INTEGER NOT NULL DEFAULT 1, created_at TEXT NOT NULL);
CREATE TABLE sessions (id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id), token_hash TEXT NOT NULL UNIQUE, expires_at TEXT NOT NULL, created_at TEXT NOT NULL);
CREATE INDEX sessions_user ON sessions(user_id);
CREATE TABLE login_throttle (key_hash TEXT PRIMARY KEY, attempts INTEGER NOT NULL, until_at TEXT NOT NULL);
CREATE TABLE vehicles (id TEXT PRIMARY KEY, kind TEXT NOT NULL CHECK(kind IN ('moto','carro')), plate TEXT UNIQUE, model TEXT, odometer_km INTEGER, status TEXT NOT NULL DEFAULT 'disponivel', driver_id TEXT REFERENCES users(id));
CREATE TABLE shifts (id TEXT PRIMARY KEY, driver_id TEXT NOT NULL REFERENCES users(id), started_at TEXT NOT NULL, ended_at TEXT, vehicle_id TEXT REFERENCES vehicles(id));
CREATE INDEX shifts_active ON shifts(driver_id,ended_at);
CREATE TABLE services (
 id TEXT PRIMARY KEY, company_id TEXT NOT NULL REFERENCES companies(id), driver_id TEXT NOT NULL REFERENCES users(id), kind TEXT NOT NULL CHECK(kind IN ('delivery','pickup','pickup_delivery')),
 recipient TEXT, pickup_address TEXT, pickup_lat REAL, pickup_lon REAL, delivery_address TEXT, delivery_lat REAL, delivery_lon REAL,
 description TEXT, volumes INTEGER NOT NULL DEFAULT 1 CHECK(volumes>0), barcode_hash TEXT UNIQUE, deadline TEXT, priority INTEGER NOT NULL DEFAULT 0,
 status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','needs_review','ready','in_route','picked_up','delivered','collected','failed','returned')),
 price_cents INTEGER NOT NULL DEFAULT 0 CHECK(price_cents>=0), created_at TEXT NOT NULL, updated_at TEXT NOT NULL, version INTEGER NOT NULL DEFAULT 1,
 created_by TEXT REFERENCES users(id), client_phone TEXT, client_opt_in INTEGER NOT NULL DEFAULT 0
);
CREATE INDEX services_driver_status ON services(driver_id,status,created_at);
CREATE INDEX services_company_date ON services(company_id,created_at);
CREATE TABLE scan_events (event_id TEXT PRIMARY KEY, service_id TEXT NOT NULL REFERENCES services(id), driver_id TEXT NOT NULL REFERENCES users(id));
CREATE TABLE routes (id TEXT PRIMARY KEY, driver_id TEXT NOT NULL REFERENCES users(id), created_at TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'ready', distance_m INTEGER, duration_s INTEGER, matrix_provider TEXT);
CREATE TABLE stops (id TEXT PRIMARY KEY, route_id TEXT NOT NULL REFERENCES routes(id), service_id TEXT NOT NULL REFERENCES services(id), sequence INTEGER NOT NULL, kind TEXT NOT NULL CHECK(kind IN ('pickup','delivery')), lat REAL NOT NULL, lon REAL NOT NULL, status TEXT NOT NULL DEFAULT 'pending', UNIQUE(route_id,sequence), UNIQUE(route_id,service_id,kind));
CREATE INDEX stops_service ON stops(service_id,status);
CREATE TABLE attempts (id TEXT PRIMARY KEY, service_id TEXT NOT NULL REFERENCES services(id), driver_id TEXT NOT NULL REFERENCES users(id), result TEXT NOT NULL CHECK(result IN ('success','failure')), reason TEXT, notes TEXT, receiver TEXT, relation TEXT, lat REAL, lon REAL, accuracy_m REAL, occurred_at TEXT NOT NULL, client_event_id TEXT NOT NULL UNIQUE);
CREATE INDEX attempts_service ON attempts(service_id,occurred_at);
CREATE TABLE proofs (id TEXT PRIMARY KEY, attempt_id TEXT NOT NULL REFERENCES attempts(id), kind TEXT NOT NULL CHECK(kind IN ('photo','signature')), object_key TEXT NOT NULL UNIQUE, content_type TEXT NOT NULL, uploaded_at TEXT NOT NULL);
CREATE TABLE gps_points (id TEXT PRIMARY KEY, shift_id TEXT NOT NULL REFERENCES shifts(id), driver_id TEXT NOT NULL REFERENCES users(id), lat REAL NOT NULL, lon REAL NOT NULL, accuracy_m REAL NOT NULL, recorded_at TEXT NOT NULL);
CREATE INDEX gps_driver_time ON gps_points(driver_id,recorded_at DESC);
CREATE TABLE messages (id TEXT PRIMARY KEY, sender_id TEXT NOT NULL REFERENCES users(id), recipient_id TEXT REFERENCES users(id), body TEXT NOT NULL, created_at TEXT NOT NULL, read_at TEXT);
CREATE INDEX messages_recipient ON messages(recipient_id,created_at DESC);
CREATE TABLE notifications (id TEXT PRIMARY KEY, user_id TEXT NOT NULL REFERENCES users(id), body TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'pending', created_at TEXT NOT NULL, read_at TEXT);
CREATE TABLE ledger (id TEXT PRIMARY KEY, service_id TEXT UNIQUE REFERENCES services(id), kind TEXT NOT NULL CHECK(kind IN ('revenue','expense')), category TEXT NOT NULL, amount_cents INTEGER NOT NULL, posted_at TEXT NOT NULL, paid_at TEXT, notes TEXT);
CREATE TABLE maintenance (id TEXT PRIMARY KEY, vehicle_id TEXT NOT NULL REFERENCES vehicles(id), scheduled_at TEXT, performed_at TEXT, description TEXT NOT NULL, cost_cents INTEGER);
CREATE TABLE audit (id TEXT PRIMARY KEY, actor_id TEXT REFERENCES users(id), action TEXT NOT NULL, subject_id TEXT, occurred_at TEXT NOT NULL, details TEXT);
INSERT INTO companies(id,name,operation,default_cents,fixed_delivery_address) VALUES
 ('boticario','Boticário','daily_delivery',1000,NULL),
 ('megatech','Megatech','on_demand',NULL,'Rua Prefeito Domingos Mocelin Neto, 704–1086, Itapira, Quatro Barras – PR, 83420-000'),
 ('vt-solucao','VT Solução','daily_delivery',NULL,NULL),
 ('brasil-convenios','Brasil Convênios','wed_fri_pickup',2000,NULL),
 ('mg-express','M&G Express','on_demand',NULL,NULL);
