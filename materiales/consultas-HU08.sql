-- HU08 - Registrar contrato y generar cuotas
-- Consultas para mostrar en pgAdmin durante la sustentacion (solo lectura).
-- Ejecutar una por una: seleccionar la consulta y presionar F5.

-- 1) Antes de la demo: inmuebles DISPONIBLES para el contrato
SELECT id_inmueble, direccion, precio_alquiler, estado
FROM inmueble
WHERE estado = 'DISPONIBLE'
ORDER BY id_inmueble;

-- 2) Antes de la demo: inquilinos ACTIVOS
SELECT id_inquilino, nombres, apellidos, dni, estado
FROM inquilino
WHERE estado = 'ACTIVO'
ORDER BY id_inquilino;

-- 3) Despues de registrar: el ultimo contrato (VIGENTE)
SELECT c.id_contrato, c.fecha_inicio, c.fecha_fin, c.monto_mensual, c.estado,
       i.direccion AS inmueble, i.estado AS estado_inmueble,
       q.nombres || ' ' || q.apellidos AS inquilino
FROM contrato c
JOIN inmueble i ON i.id_inmueble = c.id_inmueble
JOIN inquilino q ON q.id_inquilino = c.id_inquilino
ORDER BY c.id_contrato DESC
LIMIT 1;

-- 4) Las cuotas generadas automaticamente para ese ultimo contrato (una por mes, PENDIENTE)
SELECT cu.id_cuota, cu.periodo, cu.fecha_vencimiento, cu.monto, cu.estado
FROM cuota cu
WHERE cu.id_contrato = (SELECT MAX(id_contrato) FROM contrato)
ORDER BY cu.fecha_vencimiento;

-- 5) Resumen: cuantas cuotas tiene cada contrato vigente
SELECT c.id_contrato, c.fecha_inicio, c.fecha_fin, COUNT(cu.id_cuota) AS cuotas
FROM contrato c
LEFT JOIN cuota cu ON cu.id_contrato = c.id_contrato
WHERE c.estado = 'VIGENTE'
GROUP BY c.id_contrato, c.fecha_inicio, c.fecha_fin
ORDER BY c.id_contrato DESC;
