-- Llégate App · tracking autenticado del conductor y tiempo real del pasajero
--
-- Contrato canónico: lat/lng son WGS84 (EPSG:4326), numéricas y finitas. No se
-- guardan sinónimos latitude/longitude ni payloads completos del GPS. El viaje
-- conserva sus coordenadas de origen/destino; la última ubicación y el historial
-- mínimo viven en tablas separadas para no engrosar cada lectura del viaje.
--
-- La migración es aditiva y repetible. Todas las escrituras pasan por RPC
-- security definer; las tablas no tienen políticas de acceso directo.

-- ---------------------------------------------------------------------------
-- Coordenadas canónicas del viaje
-- ---------------------------------------------------------------------------
alter table public.viajes
  add column if not exists origen_lat double precision,
  add column if not exists origen_lng double precision,
  add column if not exists destino_lat double precision,
  add column if not exists destino_lng double precision;

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viajes'::regclass and conname = 'viajes_origen_coordenadas_completas'
  ) then
    alter table public.viajes add constraint viajes_origen_coordenadas_completas
      check ((origen_lat is null) = (origen_lng is null));
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viajes'::regclass and conname = 'viajes_destino_coordenadas_completas'
  ) then
    alter table public.viajes add constraint viajes_destino_coordenadas_completas
      check ((destino_lat is null) = (destino_lng is null));
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viajes'::regclass and conname = 'viajes_origen_coordenadas_validas'
  ) then
    alter table public.viajes add constraint viajes_origen_coordenadas_validas check (
      (origen_lat is null or origen_lat between -90 and 90)
      and (origen_lng is null or origen_lng between -180 and 180)
    );
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viajes'::regclass and conname = 'viajes_destino_coordenadas_validas'
  ) then
    alter table public.viajes add constraint viajes_destino_coordenadas_validas check (
      (destino_lat is null or destino_lat between -90 and 90)
      and (destino_lng is null or destino_lng between -180 and 180)
    );
  end if;
end $$;

-- ---------------------------------------------------------------------------
-- Última ubicación e historial mínimo
-- ---------------------------------------------------------------------------
create table if not exists public.viaje_ultima_ubicacion (
  viaje_id uuid primary key references public.viajes (id) on delete cascade,
  conductor_id uuid not null references public.usuarios (id) on delete cascade,
  lat double precision not null check (lat between -90 and 90),
  lng double precision not null check (lng between -180 and 180),
  secuencia bigint not null check (secuencia > 0),
  capturado_en timestamptz not null,
  recibido_en timestamptz not null default clock_timestamp(),
  actualizado_en timestamptz not null default now(),
  constraint ubicacion_captura_no_futura
    check (capturado_en <= recibido_en + interval '10 seconds')
);

create table if not exists public.viaje_historial_ubicacion (
  id bigint generated always as identity primary key,
  viaje_id uuid not null references public.viajes (id) on delete cascade,
  conductor_id uuid not null references public.usuarios (id) on delete cascade,
  lat double precision not null check (lat between -90 and 90),
  lng double precision not null check (lng between -180 and 180),
  secuencia bigint not null check (secuencia > 0),
  capturado_en timestamptz not null,
  recibido_en timestamptz not null default clock_timestamp(),
  constraint viaje_historial_ubicacion_secuencia_unico unique (viaje_id, secuencia),
  constraint historial_captura_no_futura
    check (capturado_en <= recibido_en + interval '10 seconds')
);

create index if not exists viaje_historial_ubicacion_viaje_idx
  on public.viaje_historial_ubicacion (viaje_id, secuencia desc);

do $$
begin
  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viaje_ultima_ubicacion'::regclass
      and conname = 'viaje_ultima_ubicacion_lat_valida'
  ) then
    alter table public.viaje_ultima_ubicacion add constraint viaje_ultima_ubicacion_lat_valida
      check (lat between -90 and 90);
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viaje_ultima_ubicacion'::regclass
      and conname = 'viaje_ultima_ubicacion_lng_valida'
  ) then
    alter table public.viaje_ultima_ubicacion add constraint viaje_ultima_ubicacion_lng_valida
      check (lng between -180 and 180);
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viaje_ultima_ubicacion'::regclass
      and conname = 'viaje_ultima_ubicacion_secuencia_valida'
  ) then
    alter table public.viaje_ultima_ubicacion add constraint viaje_ultima_ubicacion_secuencia_valida
      check (secuencia > 0);
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viaje_historial_ubicacion'::regclass
      and conname = 'viaje_historial_ubicacion_lat_valida'
  ) then
    alter table public.viaje_historial_ubicacion add constraint viaje_historial_ubicacion_lat_valida
      check (lat between -90 and 90);
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viaje_historial_ubicacion'::regclass
      and conname = 'viaje_historial_ubicacion_lng_valida'
  ) then
    alter table public.viaje_historial_ubicacion add constraint viaje_historial_ubicacion_lng_valida
      check (lng between -180 and 180);
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viaje_historial_ubicacion'::regclass
      and conname = 'viaje_historial_ubicacion_secuencia_valida'
  ) then
    alter table public.viaje_historial_ubicacion add constraint viaje_historial_ubicacion_secuencia_valida
      check (secuencia > 0);
  end if;

  if not exists (
    select 1 from pg_constraint
    where conrelid = 'public.viaje_historial_ubicacion'::regclass
      and conname = 'viaje_historial_ubicacion_secuencia_unico'
  ) then
    alter table public.viaje_historial_ubicacion add constraint viaje_historial_ubicacion_secuencia_unico
      unique (viaje_id, secuencia);
  end if;
end $$;

-- El conductor guardado debe ser el conductor asignado al viaje. Es una segunda
-- frontera además de la RPC: ni un mantenimiento accidental puede cruzar datos.
create or replace function public.validar_conductor_ubicacion_viaje()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
begin
  if not exists (
    select 1 from public.viajes v
    where v.id = new.viaje_id and v.conductor_id = new.conductor_id
  ) then
    raise exception 'CONDUCTOR_NO_COINCIDE_CON_VIAJE' using errcode = '23514';
  end if;
  return new;
end;
$$;

drop trigger if exists viaje_ultima_ubicacion_validar_conductor on public.viaje_ultima_ubicacion;
create trigger viaje_ultima_ubicacion_validar_conductor
  before insert or update on public.viaje_ultima_ubicacion
  for each row execute function public.validar_conductor_ubicacion_viaje();

drop trigger if exists viaje_historial_ubicacion_validar_conductor on public.viaje_historial_ubicacion;
create trigger viaje_historial_ubicacion_validar_conductor
  before insert or update on public.viaje_historial_ubicacion
  for each row execute function public.validar_conductor_ubicacion_viaje();

-- ---------------------------------------------------------------------------
-- Tickets WebSocket de un solo uso (TTL de 30 segundos)
-- ---------------------------------------------------------------------------
create table if not exists public.viaje_tickets_realtime (
  id uuid primary key default gen_random_uuid(),
  viaje_id uuid not null references public.viajes (id) on delete cascade,
  usuario_id uuid not null references public.usuarios (id) on delete cascade,
  ticket_hash text not null unique check (ticket_hash ~ '^[0-9a-f]{64}$'),
  expira_en timestamptz not null,
  creado_en timestamptz not null default now(),
  usado_en timestamptz,
  constraint viaje_ticket_realtime_vigencia_corta
    check (expira_en > creado_en and expira_en <= creado_en + interval '2 minutes'),
  constraint viaje_ticket_realtime_uso_coherente
    check (usado_en is null or usado_en >= creado_en)
);

create index if not exists viaje_tickets_realtime_vigentes_idx
  on public.viaje_tickets_realtime (expira_en)
  where usado_en is null;

-- ---------------------------------------------------------------------------
-- RPC de ubicación
-- ---------------------------------------------------------------------------
create or replace function public.registrar_ubicacion_viaje(
  p_viaje_id uuid,
  p_lat double precision,
  p_lng double precision,
  p_secuencia bigint,
  p_capturado_en timestamptz
)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
  v_viaje public.viajes%rowtype;
  v_ultima public.viaje_ultima_ubicacion%rowtype;
  v_historial public.viaje_historial_ubicacion%rowtype;
  v_recibido timestamptz;
  v_ubicacion jsonb;
  v_actual jsonb;
  v_evento jsonb;
begin
  if v_uid is null then
    raise exception 'NO_AUTORIZADO' using errcode = '42501';
  end if;

  select * into v_viaje from public.viajes where id = p_viaje_id for update;
  if not found then
    raise exception 'VIAJE_NO_ENCONTRADO' using errcode = 'P0002';
  end if;

  if v_viaje.conductor_id is distinct from v_uid then
    raise exception 'NO_AUTORIZADO' using errcode = '42501';
  end if;

  if not exists (
    select 1 from public.usuarios u
    where u.id = v_uid and u.rol = 'conductor'
  ) or not exists (
    select 1 from public.conductores_detalles d
    where d.usuario_id = v_uid and d.verificacion = 'aprobado' and d.estado <> 'bloqueado'
  ) then
    raise exception 'NO_AUTORIZADO' using errcode = '42501';
  end if;

  if v_viaje.estado not in ('aceptado', 'en_curso') then
    return jsonb_build_object('ok', false, 'motivo', 'viaje_no_activo', 'estado', v_viaje.estado);
  end if;

  if p_lat is null or p_lng is null
     or p_lat not between -90 and 90 or p_lng not between -180 and 180 then
    raise exception 'COORDENADAS_INVALIDAS' using errcode = '23514';
  end if;
  if p_secuencia is null or p_secuencia <= 0 then
    raise exception 'SECUENCIA_INVALIDA' using errcode = '23514';
  end if;
  if p_capturado_en is null then
    raise exception 'CAPTURA_INVALIDA' using errcode = '23514';
  end if;

  select * into v_ultima from public.viaje_ultima_ubicacion where viaje_id = p_viaje_id;
  select * into v_historial
    from public.viaje_historial_ubicacion
   where viaje_id = p_viaje_id and secuencia = p_secuencia;

  -- Un reintento exacto es idempotente aunque haya llegado tarde. La misma
  -- secuencia con otros datos es un conflicto, nunca una actualización silenciosa.
  if found then
    if v_historial.lat = p_lat and v_historial.lng = p_lng
       and v_historial.capturado_en = p_capturado_en then
      v_ubicacion := jsonb_build_object(
        'lat', v_historial.lat,
        'lng', v_historial.lng,
        'secuencia', v_historial.secuencia,
        'capturado_en', v_historial.capturado_en,
        'recibido_en', v_historial.recibido_en
      );
      v_actual := case when found then jsonb_build_object(
        'lat', v_ultima.lat,
        'lng', v_ultima.lng,
        'secuencia', v_ultima.secuencia,
        'capturado_en', v_ultima.capturado_en,
        'recibido_en', v_ultima.recibido_en
      ) else null end;
      return jsonb_build_object(
        'ok', true,
        'idempotente', true,
        'viaje_id', p_viaje_id,
        'estado', v_viaje.estado,
        'ubicacion', v_ubicacion,
        'ubicacion_actual', v_actual
      );
    end if;
    return jsonb_build_object('ok', false, 'motivo', 'secuencia_conflictiva', 'secuencia', p_secuencia);
  end if;

  if v_ultima.viaje_id is not null and p_secuencia <= v_ultima.secuencia then
    return jsonb_build_object(
      'ok', false,
      'motivo', 'secuencia_obsoleta',
      'secuencia', p_secuencia,
      'secuencia_actual', v_ultima.secuencia
    );
  end if;

  if v_ultima.viaje_id is not null and p_capturado_en < v_ultima.capturado_en then
    return jsonb_build_object('ok', false, 'motivo', 'captura_obsoleta');
  end if;

  -- Dos minutos de antigüedad y diez segundos de desfase futuro. La hora del
  -- servidor manda: el reloj del teléfono no puede congelar ni adelantar el mapa.
  if p_capturado_en < clock_timestamp() - interval '2 minutes'
     or p_capturado_en > clock_timestamp() + interval '10 seconds' then
    raise exception 'UBICACION_NO_FRESCA' using errcode = 'P0001';
  end if;

  -- Un único instante de recección identifica el punto en ambas tablas y hace
  -- que un reintento devuelva exactamente el mismo payload que la primera vez.
  v_recibido := clock_timestamp();
  insert into public.viaje_historial_ubicacion (
    viaje_id, conductor_id, lat, lng, secuencia, capturado_en, recibido_en
  ) values (
    p_viaje_id, v_uid, p_lat, p_lng, p_secuencia, p_capturado_en, v_recibido
  );

  insert into public.viaje_ultima_ubicacion (
    viaje_id, conductor_id, lat, lng, secuencia, capturado_en, recibido_en
  ) values (
    p_viaje_id, v_uid, p_lat, p_lng, p_secuencia, p_capturado_en, v_recibido
  )
  on conflict (viaje_id) do update
    set conductor_id = excluded.conductor_id,
        lat = excluded.lat,
        lng = excluded.lng,
        secuencia = excluded.secuencia,
        capturado_en = excluded.capturado_en,
        recibido_en = excluded.recibido_en,
        actualizado_en = v_recibido
    where viaje_ultima_ubicacion.secuencia < excluded.secuencia
    returning * into v_ultima;

  if not found then
    raise exception 'UBICACION_ACTUAL_NO_GUARDADA' using errcode = 'P0001';
  end if;

  v_ubicacion := jsonb_build_object(
    'lat', v_ultima.lat,
    'lng', v_ultima.lng,
    'secuencia', v_ultima.secuencia,
    'capturado_en', v_ultima.capturado_en,
    'recibido_en', v_ultima.recibido_en
  );
  v_evento := jsonb_build_object(
    'tipo', 'driver_location',
    'viaje_id', p_viaje_id,
    'pasajero_id', v_viaje.cliente_id,
    'estado', v_viaje.estado,
    'ubicacion', v_ubicacion
  );
  perform pg_notify('llegate_tracking', v_evento::text);

  return jsonb_build_object(
    'ok', true,
    'idempotente', false,
    'viaje_id', p_viaje_id,
    'estado', v_viaje.estado,
    'ubicacion', v_ubicacion
  );
end;
$$;

-- ---------------------------------------------------------------------------
-- Reconciliación HTTP y tickets
-- ---------------------------------------------------------------------------
create or replace function public.obtener_ubicacion_viaje(p_viaje_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
  v_viaje public.viajes%rowtype;
  v_ultima public.viaje_ultima_ubicacion%rowtype;
  v_activo boolean;
  v_fresca boolean := false;
  v_antiguedad bigint;
  v_ubicacion jsonb := null;
begin
  if v_uid is null then
    raise exception 'NO_AUTORIZADO' using errcode = '42501';
  end if;

  select * into v_viaje from public.viajes
   where id = p_viaje_id and (cliente_id = v_uid or conductor_id = v_uid);
  if not found then
    raise exception 'VIAJE_NO_ENCONTRADO' using errcode = 'P0002';
  end if;

  v_activo := v_viaje.estado in ('aceptado', 'en_curso');
  select * into v_ultima from public.viaje_ultima_ubicacion where viaje_id = p_viaje_id;
  if found then
    v_ubicacion := jsonb_build_object(
      'lat', v_ultima.lat,
      'lng', v_ultima.lng,
      'secuencia', v_ultima.secuencia,
      'capturado_en', v_ultima.capturado_en,
      'recibido_en', v_ultima.recibido_en
    );
    v_antiguedad := greatest(0, floor(extract(epoch from (clock_timestamp() - v_ultima.recibido_en)) * 1000))::bigint;
    v_fresca := v_activo and v_ultima.recibido_en >= clock_timestamp() - interval '15 seconds';
  end if;

  return jsonb_build_object(
    'ok', true,
    'viaje_id', p_viaje_id,
    'estado', v_viaje.estado,
    'activo', v_activo,
    'ubicacion', v_ubicacion,
    'fresca', v_fresca,
    'antiguedad_ms', v_antiguedad,
    'cerrado_en', coalesce(v_viaje.finalizado_en, v_viaje.cancelado_en)
  );
end;
$$;

create or replace function public.crear_ticket_realtime(p_viaje_id uuid, p_ticket_hash text)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_uid uuid := auth.uid();
  v_viaje public.viajes%rowtype;
  v_expira timestamptz;
begin
  if v_uid is null then
    raise exception 'NO_AUTORIZADO' using errcode = '42501';
  end if;
  if p_ticket_hash is null or p_ticket_hash !~ '^[0-9a-f]{64}$' then
    raise exception 'TICKET_INVALIDO' using errcode = '23514';
  end if;

  select * into v_viaje from public.viajes where id = p_viaje_id;
  if not found then
    raise exception 'VIAJE_NO_ENCONTRADO' using errcode = 'P0002';
  end if;
  if v_viaje.cliente_id is distinct from v_uid then
    raise exception 'NO_AUTORIZADO' using errcode = '42501';
  end if;
  if v_viaje.estado not in ('aceptado', 'en_curso') then
    return jsonb_build_object('ok', false, 'motivo', 'viaje_no_activo', 'estado', v_viaje.estado);
  end if;

  -- Limpieza oportunista: no quedan tickets vencidos por reconexiones normales.
  delete from public.viaje_tickets_realtime where expira_en <= now();
  v_expira := now() + interval '30 seconds';

  insert into public.viaje_tickets_realtime (viaje_id, usuario_id, ticket_hash, expira_en)
  values (p_viaje_id, v_uid, p_ticket_hash, v_expira);

  return jsonb_build_object(
    'ok', true,
    'viaje_id', p_viaje_id,
    'expira_en', v_expira,
    'ttl_segundos', 30
  );
end;
$$;

-- Esta RPC se ejecuta durante el upgrade sin JWT: el ticket aleatorio de 256
-- bits es la credencial. El UPDATE ... WHERE hace que consumo y vencimiento sean
-- atómicos incluso con dos conexiones simultáneas o varias instancias del API.
create or replace function public.consumir_ticket_realtime(p_ticket_hash text)
returns jsonb
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_ticket public.viaje_tickets_realtime%rowtype;
begin
  if p_ticket_hash is null or p_ticket_hash !~ '^[0-9a-f]{64}$' then
    return jsonb_build_object('ok', false, 'motivo', 'ticket_invalido');
  end if;

  update public.viaje_tickets_realtime t
     set usado_en = clock_timestamp()
   where t.ticket_hash = p_ticket_hash
     and t.usado_en is null
     and t.expira_en > clock_timestamp()
     and exists (
       select 1 from public.viajes v
       where v.id = t.viaje_id
         and v.cliente_id = t.usuario_id
         and v.estado in ('aceptado', 'en_curso')
     )
   returning * into v_ticket;

  if not found then
    return jsonb_build_object('ok', false, 'motivo', 'ticket_invalido');
  end if;

  return jsonb_build_object(
    'ok', true,
    'viaje_id', v_ticket.viaje_id,
    'usuario_id', v_ticket.usuario_id,
    'expira_en', v_ticket.expira_en
  );
end;
$$;

-- ---------------------------------------------------------------------------
-- Cierre y notificación PostgreSQL → WebSocket
-- ---------------------------------------------------------------------------
create or replace function public.notificar_cierre_tracking_viaje()
returns trigger
language plpgsql
security definer
set search_path = public, pg_temp
as $$
declare
  v_ultima public.viaje_ultima_ubicacion%rowtype;
  v_ubicacion jsonb := null;
  v_evento jsonb;
begin
  if new.estado not in ('cancelado', 'finalizado') or old.estado = new.estado then
    return new;
  end if;

  select * into v_ultima from public.viaje_ultima_ubicacion where viaje_id = new.id;
  if found then
    v_ubicacion := jsonb_build_object(
      'lat', v_ultima.lat,
      'lng', v_ultima.lng,
      'secuencia', v_ultima.secuencia,
      'capturado_en', v_ultima.capturado_en,
      'recibido_en', v_ultima.recibido_en
    );
  end if;

  v_evento := jsonb_build_object(
    'tipo', 'tracking_closed',
    'viaje_id', new.id,
    'pasajero_id', new.cliente_id,
    'estado', new.estado,
    'cerrado_en', coalesce(new.finalizado_en, new.cancelado_en),
    'ultima_ubicacion', v_ubicacion
  );
  perform pg_notify('llegate_tracking', v_evento::text);
  return new;
end;
$$;

drop trigger if exists viajes_notificar_cierre_tracking on public.viajes;
create trigger viajes_notificar_cierre_tracking
  after update of estado on public.viajes
  for each row when (old.estado is distinct from new.estado)
  execute function public.notificar_cierre_tracking_viaje();

-- ---------------------------------------------------------------------------
-- RLS y permisos: sin lectura directa de telemetría o tickets
-- ---------------------------------------------------------------------------
alter table public.viaje_ultima_ubicacion enable row level security;
alter table public.viaje_historial_ubicacion enable row level security;
alter table public.viaje_tickets_realtime enable row level security;

revoke all on public.viaje_ultima_ubicacion from anon, authenticated;
revoke all on public.viaje_historial_ubicacion from anon, authenticated;
revoke all on public.viaje_tickets_realtime from anon, authenticated;

grant select, insert, update, delete on
  public.viaje_ultima_ubicacion,
  public.viaje_historial_ubicacion,
  public.viaje_tickets_realtime
to service_role;

revoke all on function public.validar_conductor_ubicacion_viaje() from public, anon;
revoke all on function public.registrar_ubicacion_viaje(uuid, double precision, double precision, bigint, timestamptz) from public, anon;
revoke all on function public.obtener_ubicacion_viaje(uuid) from public, anon;
revoke all on function public.crear_ticket_realtime(uuid, text) from public, anon;
revoke all on function public.consumir_ticket_realtime(text) from public, anon;
revoke all on function public.notificar_cierre_tracking_viaje() from public, anon;

grant execute on function public.registrar_ubicacion_viaje(uuid, double precision, double precision, bigint, timestamptz) to authenticated, service_role;
grant execute on function public.obtener_ubicacion_viaje(uuid) to authenticated, service_role;
grant execute on function public.crear_ticket_realtime(uuid, text) to authenticated, service_role;
grant execute on function public.consumir_ticket_realtime(text) to anon, authenticated, service_role;

comment on table public.viaje_ultima_ubicacion is
  'Última ubicación WGS84 aceptada del conductor; una fila por viaje y escritura solo por RPC.';
comment on table public.viaje_historial_ubicacion is
  'Historial mínimo de puntos aceptados (lat/lng/secuencia/tiempos), sin payloads del proveedor GPS.';
comment on table public.viaje_tickets_realtime is
  'Tickets WebSocket hash de 256 bits, un solo uso y 30 segundos de vigencia.';
