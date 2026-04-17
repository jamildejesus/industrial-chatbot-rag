#!/usr/bin/env python3
"""
Generador de datos industriales para el sistema RAG.
Genera un archivo Excel con estructura completa para pruebas del chatbot industrial.

Uso:
    python generate_excel.py [--output industrial_knowledge.xlsx] [--upload --bucket my-bucket]

Requiere:
    pip install openpyxl google-cloud-storage
"""

import argparse
import os
import sys
from datetime import datetime
from typing import Optional

try:
    import openpyxl
    from openpyxl.styles import Font, PatternFill, Alignment, Border, Side
    from openpyxl.utils import get_column_letter
except ImportError:
    print("Error: openpyxl no instalado. Ejecuta: pip install openpyxl")
    sys.exit(1)

# ─── Datos industriales realistas ────────────────────────────────────────────

INDUSTRIAL_DATA = [
    {
        "What is the problem": "Pérdida de presión en sistema hidráulico de prensa",
        "Why": "Desgaste progresivo de sellos internos por ciclos de trabajo excesivos y contaminación del fluido",
        "Who": "Operador de prensas turno A",
        "When": "Durante operación de estampado en producción continua",
        "Where": "Línea de prensas hidráulicas, área de conformado de chapa",
        "How": "Medición con manómetro de presión diferencial; caída de 80 a 45 bar en 20 ciclos",
        "How much": "Pérdida del 43% de presión nominal; 15% reducción de velocidad de ciclo",
        "Symptom_1": "Caída de presión en manómetro principal",
        "Symptom_2": "Velocidad de descenso del pistón reducida",
        "Symptom_3": "Ruido de cavitación en bomba hidráulica",
        "Symptom_4": "Temperatura del aceite elevada (>65°C)",
        "Symptom_5": "Micro-goteo en juntas del cilindro",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Sellos hidráulicos del cilindro principal desgastados por superar 500,000 ciclos de trabajo",
        "Contramedida_Rapida": "Reducir ciclos por hora al 70%; monitorear presión cada 30 min; aislar prensa si presión cae <40 bar",
        "Contramedida": "Reemplazar kit completo de sellos hidráulicos (P/N HYD-0234-KIT); cambiar aceite hidráulico ISO VG 46; limpiar filtro de retorno; programar reemplazo preventivo cada 400,000 ciclos"
    },
    {
        "What is the problem": "Sobrecalentamiento de motor eléctrico de compresor de tornillo",
        "Why": "Obstrucción de rejillas de ventilación por acumulación de partículas de polvo metálico del proceso de maquinado",
        "Who": "Técnico de mantenimiento mecánico",
        "When": "Turno nocturno, después de 8 horas de operación continua",
        "Where": "Sala de compresores, línea de suministro de aire comprimido",
        "How": "Termómetro infrarrojo detecta 95°C en carcasa del motor (nominal: 65°C); sensor térmico activa alarma",
        "How much": "30°C sobre temperatura nominal; reducción de eficiencia del 25%",
        "Symptom_1": "Alarma de sobretemperatura activa",
        "Symptom_2": "Temperatura de carcasa 95°C (máx. 75°C)",
        "Symptom_3": "Olor a barniz quemado en devanados",
        "Symptom_4": "Reducción de caudal de aire entregado",
        "Symptom_5": "Ruido anormal en rodamientos por expansión térmica",
        "Symptom_6": "Consumo de corriente elevado (130% nominal)",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Filtros de ventilación colmatados al 85% por polvo metálico; flujo de aire de enfriamiento reducido al 30% del nominal",
        "Contramedida_Rapida": "Parar motor inmediatamente; ventilar el área; esperar enfriamiento 45 min; limpiar rejillas con aire comprimido a 4 bar",
        "Contramedida": "Instalar prefiltros metálicos en aspiración de ventilación; establecer programa de limpieza semanal de filtros; agregar sensor de presión diferencial en filtros para mantenimiento predictivo"
    },
    {
        "What is the problem": "Vibración excesiva en compresor centrífugo de alta velocidad",
        "Why": "Desbalanceo del rotor causado por acumulación asimétrica de depósitos calcáreos en álabes del impelente",
        "Who": "Ingeniero de proceso",
        "When": "A partir de las 2,000 horas de operación; incremento gradual en últimas 3 semanas",
        "Where": "Compresor de proceso C-201, planta de síntesis",
        "How": "Analizador de vibraciones: nivel 12 mm/s RMS en cojinete DE (límite: 4.5 mm/s); espectro muestra componente 1X dominante",
        "How much": "Vibración 2.7x sobre límite de alarma; riesgo de daño en sellos de carbono y cojinetes",
        "Symptom_1": "Nivel de vibración 1X elevado (12 mm/s)",
        "Symptom_2": "Incremento gradual en tendencia histórica",
        "Symptom_3": "Temperatura de cojinetes elevada 8°C sobre línea base",
        "Symptom_4": "Micro-fisuras detectadas en sellado de gas seco",
        "Symptom_5": "Fluctuación de presión de descarga ±0.3 bar",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Desbalanceo dinámico del rotor: masa equivalente 45 g a radio 120 mm en plano del impelente por incrustaciones calcáreas",
        "Contramedida_Rapida": "Reducir velocidad al 80% del nominal; activar monitoreo continuo de vibraciones; programar parada antes de alcanzar nivel de peligro (16 mm/s)",
        "Contramedida": "Parada programada para limpieza química de rotor con solución de ácido cítrico al 5%; rebalanceo dinámico in-situ con tolerancia G2.5; revisar calidad del agua de sello; establecer CIP cada 1,500 horas"
    },
    {
        "What is the problem": "Fallo intermitente de variador de frecuencia en banda transportadora",
        "Why": "Daño en condensadores del bus DC interno por armónicos de red fuera de especificación causados por carga no lineal en el mismo circuito",
        "Who": "Electricista instrumentista",
        "When": "Aleatoriamente durante cambios de velocidad de 20 a 60 Hz; 3-4 veces por turno",
        "Where": "Banda transportadora B-05, salida de horno de tratamiento térmico",
        "How": "Código de fallo E-05 en display del variador; analizador de red muestra THD de corriente 32% (máx. permitido: 8%)",
        "How much": "4 paradas no programadas por turno; pérdida de 180 piezas/turno; costo estimado $2,400 USD/día",
        "Symptom_1": "Error E-05: sobretensión en bus DC",
        "Symptom_2": "Reinicio automático cada 2-3 horas",
        "Symptom_3": "Calentamiento anormal del disipador del variador",
        "Symptom_4": "Fluctuación de velocidad durante aceleración",
        "Symptom_5": "LED de alarma de temperatura activo",
        "Symptom_6": "Ruido electromagnético en cables de motor cercanos",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Condensadores del bus DC degradados (capacitancia medida: 680 μF vs 1,200 μF nominal) por armónicos de red; nivel THD 32% genera picos de tensión que dañan el bus",
        "Contramedida_Rapida": "Instalar reactancia de línea de 3% en entrada del variador; reducir rango de aceleración a 20 segundos; monitorear temperatura del disipador",
        "Contramedida": "Reemplazar condensadores del bus DC por componentes de mayor rating (105°C, 2,000 μF); instalar filtro activo de armónicos (AFE) en el tablero; separar circuito del variador de cargas no lineales; calibrar protección de sobretensión"
    },
    {
        "What is the problem": "Desgaste prematuro de rodamientos en molino de bolas",
        "Why": "Lubricación insuficiente por obstrucción de conductos de grasa y uso de lubricante incorrecto con viscosidad inadecuada para las condiciones de carga",
        "Who": "Mecánico de mantenimiento preventivo",
        "When": "A las 1,200 horas de operación (vida útil esperada: 8,000 horas)",
        "Where": "Molino de bolas MB-03, sección de molienda fina",
        "How": "Análisis de aceite: partículas de hierro 850 ppm (límite: 100 ppm); ultrasonido detecta dB score 52 (alarma: 35)",
        "How much": "Vida útil reducida al 15%; costo de rodamiento FAG 23060 = $3,200 USD; tiempo de reemplazo 16 horas",
        "Symptom_1": "Temperatura de rodamiento elevada 78°C (máx: 55°C)",
        "Symptom_2": "Ruido de crepitación audible a 3 metros",
        "Symptom_3": "Aumento de partículas metálicas en análisis de aceite",
        "Symptom_4": "Score de ultrasonido >35 dB (alarma)",
        "Symptom_5": "Consumo de corriente del motor 15% sobre nominal",
        "Symptom_6": "Vibración elevada en frecuencia de defecto de rodamiento (BPFO)",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Lubricante ISO VG 220 EP utilizado en lugar de EP VG 320 requerido; conductos de lubricación obstruidos por grasa solidificada; intervalo de relubricación excedido 40%",
        "Contramedida_Rapida": "Inyectar grasa SKF LGEP2 por conducto de emergencia; reducir carga al 60%; monitorear temperatura cada 2 horas",
        "Contramedida": "Reemplazar rodamiento FAG 23060 CC/W33; limpiar conductos de lubricación con disolvente; establecer plan de lubricación automática con bomba Perma STAR VARIO; cambiar a grasa EP VG 320; reducir intervalo de reengrase a 500 horas"
    },
    {
        "What is the problem": "Contaminación de producto en mezcladora por fuga de sello mecánico",
        "Why": "Sello mecánico del eje de la mezcladora falló por operación fuera del rango de presión nominal durante proceso CIP (Clean In Place) a alta presión",
        "Who": "Supervisor de calidad y operador de mezcla",
        "When": "Inmediatamente después del ciclo CIP a 6 bar durante limpieza del turno",
        "Where": "Mezcladora MX-07, sala de producción farmacéutica",
        "How": "Análisis de lote detecta contaminación por ion hierro >0.5 ppm; inspección visual muestra trazas de aceite en producto",
        "How much": "Lote contaminado de 2,000 kg valorado en $45,000 USD; cuarentena de línea 8 horas",
        "Symptom_1": "Trazas de aceite visible en producto",
        "Symptom_2": "Ion Fe > 0.5 ppm en análisis de calidad",
        "Symptom_3": "Goteo en zona de sello durante operación",
        "Symptom_4": "Aumento de temperatura en zona de sello",
        "Symptom_5": "Alarma de presión de barrera activa",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Presión de CIP 6 bar excede presión de diseño del sello mecánico (4 bar máx); cara de sello de carburo de silicio fisurada; fluido de barrera contaminado ingresa al producto",
        "Contramedida_Rapida": "Detener producción; aislar y cuarentenar lote MX-07-2024-001; documentar evento para trazabilidad; verificar integridad de lotes anteriores",
        "Contramedida": "Reemplazar sello mecánico por modelo API Plan 53B con rating 8 bar; instalar válvula limitadora de presión en línea CIP a 3.5 bar; revisar SOP de limpieza; calificar nuevo sello según FDA 21 CFR"
    },
    {
        "What is the problem": "Derrame de aceite lubricante en cadena de transmisión de horno rotativo",
        "Why": "Junta de sellado del reductor de velocidad degradada por exposición a temperaturas superiores a su rango de operación nominal",
        "Who": "Operador de horno rotativo HR-02",
        "When": "Durante operación a plena carga, temperatura ambiente >38°C en verano",
        "Where": "Reductor principal del horno rotativo HR-02, zona de clinkerización",
        "How": "Inspección visual detecta charco de aceite ISO VG 220 bajo reductor; nivel de aceite en visor cayó 40% en 4 horas",
        "How much": "Pérdida de 8 litros de aceite/día; riesgo de parada no programada de horno (costo: $120,000 USD/día)",
        "Symptom_1": "Mancha de aceite bajo el reductor",
        "Symptom_2": "Nivel de aceite descendiendo en visor",
        "Symptom_3": "Temperatura del reductor 95°C (máx: 75°C)",
        "Symptom_4": "Olor a aceite quemado",
        "Symptom_5": "Ruido de engranajes por lubricación deficiente",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Retenes Simmerring de NBR degradados (temperatura máx NBR: 120°C); temperatura real del reductor 95°C + temperatura ambiente 38°C supera capacidad del sello; elastómero endurecido pierde elasticidad",
        "Contramedida_Rapida": "Rellenar aceite ISO VG 220 GL-4; instalar colector de goteo provisional; reducir carga del horno al 80%; aumentar frecuencia de inspección a cada 2 horas",
        "Contramedida": "Reemplazar retenes por tipo FKM/Viton (temperatura máx: 200°C); instalar enfriador de aceite en circuito del reductor; agregar termómetro digital con alarma a 80°C; establecer análisis de aceite mensual"
    },
    {
        "What is the problem": "Fallo de cilindro neumático en estación de ensamble robotizado",
        "Why": "Desgaste de vástago del cilindro neumático por contaminación con virutas de aluminio que penetraron a través del limpiacristales de vástago dañado",
        "Who": "Técnico de automatización",
        "When": "Durante ciclo de prensado de componente de aluminio; frecuencia: 2-3 veces por semana",
        "Where": "Estación robótica E-08, línea de ensamble de autopartes, celda 3",
        "How": "Sensor de posición detecta desplazamiento de 3mm fuera de tolerancia; tiempo de ciclo aumenta 0.8 segundos",
        "How much": "Desviación dimensional >0.5mm en producto; 12 piezas rechazadas/hora; OEE reducido 8%",
        "Symptom_1": "Posición final del cilindro fuera de tolerancia",
        "Symptom_2": "Tiempo de ciclo incrementado",
        "Symptom_3": "Fuga de aire por sello de vástago",
        "Symptom_4": "Marcas de rayado en vástago cromado",
        "Symptom_5": "Presión de trabajo inestable (±0.3 bar)",
        "Symptom_6": "Virutas metálicas visibles en zona de limpiacristales",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Limpiacristales de vástago (item 15, P/N PME-CL-25) roto permite entrada de virutas de Al; partículas abrasivas raspan vástago cromado Ø25mm; desgaste altera posición final ±3mm",
        "Contramedida_Rapida": "Instalar protector de fuelle provisional sobre vástago; limpiar virutas con trapo sin pelusa; verificar presión de alimentación 5-6 bar; reducir velocidad de ciclo 15%",
        "Contramedida": "Reemplazar cilindro SMC CDQ2B25-50DZ por unidad nueva; instalar fuelle de protección permanente (SMC BJ5-25-100); revisar proceso de corte de aluminio para minimizar proyección de virutas; inspeccionar mensualmente limpiacristales"
    },
    {
        "What is the problem": "Corrosión acelerada en intercambiador de calor de cáscara y tubos",
        "Why": "pH del agua de enfriamiento por debajo del rango de control debido a fallo en dosificadora de inhibidor de corrosión durante fin de semana sin supervisión",
        "Who": "Operador de planta de agua y técnico de instrumentación",
        "When": "Detectado el lunes en inspección rutinaria; fallo de dosificadora iniciado el viernes anterior",
        "Where": "Intercambiador de calor IC-03, sistema de agua de enfriamiento primario",
        "How": "pH medido 5.2 (rango de control: 7.5-8.5); inspección visual muestra picaduras en tubos de acero al carbono",
        "How much": "40 tubos con picaduras localizadas; espesor reducido 30% en zona afectada; riesgo de perforación en 2-3 semanas",
        "Symptom_1": "pH del agua de enfriamiento 5.2 (muy ácido)",
        "Symptom_2": "Picaduras visibles en tubos del intercambiador",
        "Symptom_3": "Partículas de óxido en filtro de retorno",
        "Symptom_4": "Temperatura de salida del proceso elevada 3°C",
        "Symptom_5": "Consumo de inhibidor de corrosión en cero",
        "Symptom_6": "Color rojizo del agua de enfriamiento",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Dosificadora de inhibidor BWT RONDOPHOS falló (obstrucción en inyector) durante 72 horas; pH descendió de 7.8 a 5.2; acero ASTM A179 desarrolló corrosión galvánica acelerada",
        "Contramedida_Rapida": "Dosificación manual de inhibidor para elevar pH a 7.5-8.5 en 4 horas; aislar intercambiador del circuito de proceso; análisis de agua cada 2 horas",
        "Contramedida": "Reemplazar intercambiador o tubos afectados con tubos de titanio Gr.2; instalar dosificadora redundante en paralelo con selector automático; implementar alarma de pH con notificación SMS; revisar procedimiento de guardia nocturna"
    },
    {
        "What is the problem": "Falla de válvula de control de flujo en planta química",
        "Why": "Formación de cristales de producto en el cuerpo de la válvula de control por enfriamiento local debajo del punto de solidificación del proceso",
        "Who": "Ingeniero de proceso",
        "When": "Durante reducción de caudal al 15% de apertura; temperatura ambiente <5°C en invierno",
        "Where": "Válvula de control FCV-2301, línea de producto P-6 entre reactores R-01 y R-02",
        "How": "Señal de posición muestra 15% pero caudal real medido es 0 L/min; presión diferencial 8 bar sin flujo",
        "How much": "Bloqueo total de flujo; parada de reactor R-02; pérdida de producción $28,000 USD/hora",
        "Symptom_1": "Caudal medido cero con válvula al 15%",
        "Symptom_2": "Alta presión diferencial en válvula",
        "Symptom_3": "Posición del vástago no responde a señal 4-20mA",
        "Symptom_4": "Temperatura de línea 8°C bajo punto de solidificación",
        "Symptom_5": "Alarma de flujo mínimo activa en DCS",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Producto solidifica a 22°C; temperatura en cuerpo de válvula descendió a 14°C en zona sin aislamiento; cristales bloquean obturador bola de 2\" DN50; presión diferencial 8 bar no puede abrir válvula",
        "Contramedida_Rapida": "Aplicar traceado de vapor en cuerpo de válvula para elevar temperatura >30°C; mantener caudal mínimo 20% para evitar solidificación; aislar reactor R-02 en modo seguro",
        "Contramedida": "Instalar traceado eléctrico con control de temperatura en toda la línea P-6; reemplazar válvula de bola por válvula de cuerpo jacketado con paso de vapor; agregar sensor de temperatura en cuerpo de válvula con alarma a 20°C"
    },
    {
        "What is the problem": "Ruptura de manga filtrante en sistema de filtración de polvos",
        "Why": "Mangas de filtro PTFE superlaminado superaron vida útil sin reemplazo programado y operaron con diferencial de presión 2.5x superior al nominal por déficit de limpieza por pulsos",
        "Who": "Operador de sistema de control de polvo",
        "When": "Después de 14,000 horas de operación (vida útil recomendada: 8,000 horas)",
        "Where": "Filtro de mangas FM-01, sistema de captación de polvo en molienda",
        "How": "Opacímetro en chimenea detecta 180 mg/Nm3 (límite legal: 30 mg/Nm3); presión diferencial 350 mbar (nominal: 100-150 mbar)",
        "How much": "Emisión 6x sobre límite legal; riesgo de multa $50,000 USD; parada obligatoria de planta",
        "Symptom_1": "Opacidad en chimenea visible a simple vista",
        "Symptom_2": "Presión diferencial 350 mbar (límite: 150 mbar)",
        "Symptom_3": "Polvo en zona limpia del filtro",
        "Symptom_4": "Alarma de emisiones en CEMS activa",
        "Symptom_5": "Eficiencia de limpieza por pulsos reducida",
        "Symptom_6": "Polvo de proceso en área exterior",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Mangas de PTFE 6m x Ø160mm con 14,000 horas de vida vs 8,000 horas recomendadas; ruptura por fatiga mecánica en zona de abrazadera superior; electroválvulas de pulso de 4 toberas sin mantenimiento reducen efectividad de limpieza al 40%",
        "Contramedida_Rapida": "Parar proceso de molienda; aislar FM-01; limpiar mangas restantes con pulso manual; instalar tapón provisional en manga rota",
        "Contramedida": "Reemplazar las 120 mangas de PTFE superlaminado; revisar y reemplazar electroválvulas de pulso defectuosas; establecer programa de reemplazo preventivo a 7,000 horas; implementar monitoreo continuo de diferencial de presión con alarma a 180 mbar"
    },
    {
        "What is the problem": "Fallo de PLC Siemens S7-400 en línea de producción automática",
        "Why": "Corte de energía en módulo de alimentación redundante por fallo de batería de respaldo que no fue reemplazada en mantenimiento preventivo anual",
        "Who": "Técnico de automatización e instrumentista eléctrico",
        "When": "Durante micro-corte de red eléctrica de 800ms; evento registrado en SCADA a las 03:14 AM",
        "Where": "Tablero de control TC-01, sala de control de línea de ensamble automático",
        "How": "PLC pasa a modo STOP; HMI pierde comunicación; línea se detiene en estado no seguro con robots en posición intermedia",
        "How much": "Parada de línea 3.5 horas; 420 piezas no producidas; costo $31,500 USD",
        "Symptom_1": "PLC en modo STOP (LED rojo activo)",
        "Symptom_2": "Pérdida de comunicación Profibus con robots",
        "Symptom_3": "HMI muestra pantalla roja de error fatal",
        "Symptom_4": "Todos los robots en posición segura de emergencia",
        "Symptom_5": "Alarma de fallo de alimentación 24VDC activa",
        "Symptom_6": "Log de SCADA muestra pérdida de datos de proceso",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Batería de litio 3.6V del módulo PS407 agotada (vida útil: 3-5 años; última reemplazo: hace 7 años); micro-corte de 800ms genera pérdida de retención de RAM del programa de usuario; PLC arranca sin imagen de proceso válida",
        "Contramedida_Rapida": "Recargar programa desde tarjeta MMC al PLC; reiniciar secuencia desde posición home en todos los robots; verificar estado de entradas/salidas antes de arrancar; verificar integridad de programa con checksum",
        "Contramedida": "Reemplazar batería PS407 inmediatamente; implementar UPS APC 3kVA en alimentación del tablero TC-01; crear procedimiento de backup de programa en servidor centralizado; incluir verificación de batería en mantenimiento anual; considerar migración a PLC con supercapacitor"
    },
    {
        "What is the problem": "Desalineación de banda transportadora en horno de túnel",
        "Why": "Desgaste asimétrico de rodillos de retorno por acumulación de material del proceso en un lateral de la banda, generando desbalance de tensión",
        "Who": "Operador de horno de túnel y técnico de mantenimiento",
        "When": "Gradualmente en primeras 2 horas de turno; empeora con temperatura del horno >900°C",
        "Where": "Horno de túnel HT-03, sección de calentamiento, zona de entrada",
        "How": "Sensor de desalineación activa alarma; banda desplazada 45mm del centro (límite: 15mm); riesgo de contacto con estructura del horno",
        "How much": "Desplazamiento 3x sobre límite; riesgo de rotura de banda ($85,000 USD de reemplazo) y parada de 5 días",
        "Symptom_1": "Alarma de desalineación de banda activa",
        "Symptom_2": "Banda desplazada 45mm del eje central",
        "Symptom_3": "Desgaste visible en borde lateral de banda",
        "Symptom_4": "Ruido de rozamiento con guías laterales",
        "Symptom_5": "Temperatura irregular entre bordes de banda",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "3 rodillos de retorno con diferencia de diámetro >4mm entre extremos por depósito de escamas de óxido en lado izquierdo; diferencia de tensión genera fuerza lateral de 180N que desplaza banda progresivamente",
        "Contramedida_Rapida": "Activar rodillos autocentrantes de emergencia; reducir velocidad de banda al 60%; ajustar manualmente tensión en tambor de ajuste hasta centrar banda; monitorear cada 30 minutos",
        "Contramedida": "Reemplazar 3 rodillos de retorno dañados por rodillos de acero inoxidable 316L con recubrimiento cerámico; instalar sistema de limpieza automática de rodillos (rascadores); calibrar sistema de autocentrado; implementar inspección semanal de perfil de rodillos"
    },
    {
        "What is the problem": "Fuga de gas refrigerante R-134a en sistema de climatización industrial",
        "Why": "Corrosión por picaduras en tubería de cobre de la línea de líquido causada por contaminación con ácido fluorhídrico de proceso adyacente",
        "Who": "Técnico de refrigeración certificado",
        "When": "Detectado en inspección mensual; fuga activa durante 3-4 semanas según tendencia de presión",
        "Where": "Sistema de climatización AC-05, sala de cuarto limpio ISO 7",
        "How": "Detector de fugas electrónico detecta concentración >1,000 ppm R-134a en zona de línea de líquido; presión de carga reducida en 25%",
        "How much": "Pérdida estimada de 2.5 kg de R-134a; temperatura de cuarto limpio fuera de especificación ±2°C; riesgo de contaminación de proceso",
        "Symptom_1": "Alarma de presión baja en línea de líquido",
        "Symptom_2": "Temperatura de cuarto limpio >21°C (especificación: 20°C ±0.5°C)",
        "Symptom_3": "Detector de fugas activo en zona de tubería",
        "Symptom_4": "Escarcha en zona de la fuga por evaporación",
        "Symptom_5": "Compresores con mayor tiempo de marcha",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Ácido fluorhídrico (HF) del proceso adyacente atacó tubería de cobre Cu-DHP creando picaduras de 0.3-0.8mm de diámetro; mecanismo de corrosión por ataque ácido sobre cobre en presencia de humedad",
        "Contramedida_Rapida": "Aislar sistema y recuperar refrigerante según norma EPA 608; instalar unidad de climatización portátil de respaldo; restaurar temperatura de cuarto limpio en máx 2 horas",
        "Contramedida": "Reemplazar toda la tubería de cobre por tubería de acero inoxidable 316L en zona afectada; instalar barrera física de separación entre líneas de proceso y refrigeración; implementar monitoreo continuo de HF ambiental; recarga certificada de R-134a con registro de trazabilidad"
    },
    {
        "What is the problem": "Error de posicionamiento en robot KUKA KR 500 de soldadura",
        "Why": "Deriva de posición en eje 4 (J4) por holgura en engranaje de la reductora RV tras superar ciclos de mantenimiento sin lubricación adecuada",
        "Who": "Programador de robots y técnico de mantenimiento robotizado",
        "When": "Progresivamente durante últimas 2 semanas; error de posición creciente de 0.1 a 1.8mm",
        "Where": "Celda de soldadura MIG, robot KUKA KR 500-3 P, posición C4 de la línea de carrocería",
        "How": "Medición con tracker láser API: error de repetibilidad eje J4 de ±1.8mm (especificación: ±0.08mm); seguimiento de tendencia muestra incremento lineal",
        "How much": "Error 22x sobre especificación; 100% de cordones de soldadura fuera de tolerancia; toda la producción rechazada",
        "Symptom_1": "Error de posición J4 >1.5mm en tracker láser",
        "Symptom_2": "Calidad de soldadura fuera de especificación visual",
        "Symptom_3": "Ruido de clic-clic en eje 4 durante movimiento",
        "Symptom_4": "Temperatura de reductora J4 elevada 12°C",
        "Symptom_5": "Par de motor J4 incrementado 18% en telemetría",
        "Symptom_6": "Alarma de corriente en servo J4",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Reductora cicloidal Nabtesco RV-160E con holgura >0.15° (límite: 0.05°) por lubricante MOLYWHITE degradado; 28,000 horas sin reemplazo de lubricante vs intervalo recomendado de 12,000 horas",
        "Contramedida_Rapida": "Compensar offset de eje J4 en programa KUKA WorkVisual; reducir velocidad de ejes al 60%; inspeccionar calidad de soldadura 100% con cámara de visión",
        "Contramedida": "Reemplazar reductora Nabtesco RV-160E (P/N 0556-002) por unidad nueva; relubricar con MOLYWHITE RE No.00 (700g); recalibración completa del robot con API Tracker; establecer programa de lubricación a 10,000 horas y verificación de holgura anual"
    },
    {
        "What is the problem": "Inestabilidad de caudal en bomba dosificadora de reactivo",
        "Why": "Desgaste de membrana de PTFE por operación con producto fuera de pH de especificación de diseño de la bomba dosificadora",
        "Who": "Operador de planta de tratamiento de aguas",
        "When": "En los últimos 5 días de operación continua; caudal variable ±40%",
        "Where": "Bomba dosificadora BD-12, adición de hipoclorito de sodio en planta de tratamiento",
        "How": "Caudalímetro ultrasónico registra caudal variable entre 4 y 11 L/h (set point: 7.5 L/h); presión de descarga fluctúa ±0.8 bar",
        "How much": "Variación de ±47% en dosificación; riesgo de dosificación insuficiente (infección) o excesiva (corrosión en tuberías downstream)",
        "Symptom_1": "Caudal de dosificación inestable ±40%",
        "Symptom_2": "Fluctuación de presión de descarga",
        "Symptom_3": "Golpeteo irregular de la bomba peristáltica",
        "Symptom_4": "Fuga de hipoclorito por sello de membrana",
        "Symptom_5": "Alarma de caudal mínimo en SCADA",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Membrana PTFE 15mm perforada en zona de flexión máxima; hipoclorito al 12.5% (pH 13) en contacto con PTFE sin recubrimiento a temperatura >40°C genera micro-fisuras; vida útil de membrana 3 meses vs 14 meses sin reemplazo",
        "Contramedida_Rapida": "Cambiar a bomba peristáltica de respaldo; ajustar dosificación manualmente; verificar cloro residual en punto de dosificación cada 2 horas",
        "Contramedida": "Reemplazar membrana PTFE por membrana PVDF con recubrimiento cerámico (resistente pH 0-14, temperatura 80°C); instalar enfriador de producto para mantener temperatura <35°C; programar reemplazo preventivo de membrana cada 2,000 horas"
    },
    {
        "What is the problem": "Rotura de diente en engranaje helicoidal de caja de cambios industrial",
        "Why": "Impacto de carga de choque por inicio con carga plena del transportador sin rampa de aceleración programada en variador de frecuencia",
        "Who": "Operador de línea y mecánico de turno",
        "When": "Al inicio del turno matutino; primer arranque después de parada del fin de semana",
        "Where": "Caja reductora de transportador de mineral TC-08, mina subterránea nivel -320m",
        "How": "Ruido de impacto seco audible a 50m; vibración de 25mm/s RMS; transportador se detiene inmediatamente por par excesivo",
        "How much": "Diente roto en piñón de entrada Z=18; transportador fuera de servicio; costo de engranaje $4,200 USD; tiempo de reparación estimado 20 horas",
        "Symptom_1": "Ruido de impacto seco al arranque",
        "Symptom_2": "Vibración 25mm/s RMS (límite: 7mm/s)",
        "Symptom_3": "Temperatura de caja elevada 40°C sobre nominal",
        "Symptom_4": "Partículas metálicas en aceite del reductor",
        "Symptom_5": "Par de arranque 4.5x par nominal",
        "Symptom_6": "Transportador detenido por sobrecarga",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Arranque directo sin rampa de velocidad genera par de choque 4.5x par nominal; diente de piñón Z=18 acero 18CrNiMo7-6 supera tensión de flexión de Hertz 1,800 MPa; grieta de fatiga propagada durante 3 semanas de arranques directos",
        "Contramedida_Rapida": "Bloquear transportador y señalizar; extraer aceite para análisis de partículas; evaluar daños en rueda Z=87 acoplada; documentar para aseguradora",
        "Contramedida": "Reemplazar piñón Z=18 y inspeccionar rueda Z=87 por magnetoscopía; programar rampa de aceleración de 30 segundos en variador ABB ACS880; establecer límite de par de arranque máx. 1.8x nominal; análisis de aceite mensual con ferrografía"
    },
    {
        "What is the problem": "Fallo de sensor de nivel ultrasónico en tanque de producto terminado",
        "Why": "Depósitos de espuma del producto se adhieren al transductor del sensor y atenúan la señal ultrasónica, generando lecturas falsas de nivel bajo",
        "Who": "Operador de sala de control y técnico de instrumentación",
        "When": "Principalmente durante llenado a alta velocidad de agitación (>120 RPM); 2-3 veces por semana",
        "Where": "Tanque de almacenamiento T-15, planta de producción de detergentes",
        "How": "Sensor Siemens SITRANS LU150 reporta nivel 20% cuando medición manual confirma 85%; diferencia de 65% en lectura",
        "How much": "Error de medición 65%; riesgo de desbordamiento por llenado excesivo basado en lectura falsa; potencial de derrame 12,000 litros",
        "Symptom_1": "Lectura de nivel 20% con tanque al 85%",
        "Symptom_2": "Alarma de nivel bajo activa erróneamente",
        "Symptom_3": "Espuma visible sobre superficie del producto",
        "Symptom_4": "Señal ultrasónica con amplitud reducida",
        "Symptom_5": "Lecturas estables (sin fluctuación) indican espejo falso",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Tensoactivos aniónicos del producto (LABSA) generan espuma estable de 200-300mm; espuma amortigua señal ultrasónica a 80KHz; costra de 8mm de espesor en transductor reduce potencia de emisión en 70%",
        "Contramedida_Rapida": "Limpieza manual del transductor con agua caliente; verificar nivel manualmente cada 2 horas; activar limitador de llenado manual",
        "Contramedida": "Reemplazar sensor ultrasónico por radar de onda guiada Endress+Hauser Levelflex FMP51 (inmune a espuma); instalar boquilla de purga de agua en zona de transductor para limpieza automática; agregar sensor de desbordamiento como respaldo independiente"
    },
    {
        "What is the problem": "Desgaste prematuro de revestimiento cerámico en molino de impacto",
        "Why": "Material de alimentación supera la dureza Mohs especificada de diseño del revestimiento por mezcla incorrecta de materias primas en el proceso upstream",
        "Who": "Responsable de producción y supervisor de calidad de materia prima",
        "When": "A las 800 horas de operación (vida útil esperada: 3,500 horas)",
        "Where": "Molino de impacto MI-02, sección de molienda primaria, línea de producción de cerámica técnica",
        "How": "Inspección visual durante parada programada muestra desgaste del 60% en placas de impacto; perfil de producto fuera de especificación granulométrica",
        "How much": "Vida útil reducida al 23%; costo de revestimiento $18,000 USD; impacto en granulometría de producto causa rechazos 15%",
        "Symptom_1": "Desgaste visible de placas de impacto",
        "Symptom_2": "Granulometría D90 fuera de especificación",
        "Symptom_3": "Consumo de energía específica incrementado 20%",
        "Symptom_4": "Temperatura de carcasa elevada por rozamiento",
        "Symptom_5": "Tasa de producción reducida para mantener calidad",
        "Symptom_6": "",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Materia prima de zirconia (ZrO2) mezclada con carburo de silicio (SiC) de dureza Mohs 9.5 vs dureza de diseño del revestimiento de alúmina de Mohs 9.0; error de gestión de almacén mezcló materiales; SiC abrasivo desgasta revestimiento 4x más rápido",
        "Contramedida_Rapida": "Detener alimentación de lote contaminado; clasificar y separar materias primas; verificar stock en almacén; cuarentena de producto fabricado con material mezclado",
        "Contramedida": "Reemplazar revestimiento de Al2O3 por carburo de silicio (SiC) resistente a materiales duros; implementar análisis XRF de materia prima en recepción; establecer silos separados con etiquetado RFID; procedimiento de cambio de material con verificación de dureza Mohs"
    },
    {
        "What is the problem": "Parada repentina de torre de enfriamiento por desbalance de distribución de agua",
        "Why": "Obstrucción de boquillas de distribución por incrustaciones calcáreas causadas por dureza excesiva del agua de reposición y fallo del sistema de dosificación de antiincrustante",
        "Who": "Operador de servicios generales",
        "When": "Detectado en medición de temperatura de agua de retorno; empeoró durante 3 semanas",
        "Where": "Torre de enfriamiento TE-02, sistema de agua de proceso planta A",
        "How": "Diferencia de temperatura agua-aire 15°C vs 22°C nominal; inspección de boquillas: 35% bloqueadas al 100%, 45% bloqueadas al 60%",
        "How much": "Capacidad de enfriamiento reducida 40%; temperatura de agua de proceso 8°C sobre set point; equipos de proceso en alarma de temperatura",
        "Symptom_1": "Temperatura de agua fría 8°C sobre set point",
        "Symptom_2": "Distribución irregular de agua en relleno",
        "Symptom_3": "35% de boquillas sin flujo visible",
        "Symptom_4": "Incrustaciones blancas en relleno y boquillas",
        "Symptom_5": "Dosificadora de antiincrustante en alarma de nivel",
        "Symptom_6": "Dureza del agua ciclos >8 (especificación: máx 5)",
        "Symptom_7": "",
        "Symptom_8": "",
        "Cause": "Dureza del agua de ciclos 8.2 (límite: 5) por fallo de dosificadora de antiincrustante Nalco 3DT265 (2 semanas sin dosificación); incrustaciones de CaCO3 bloquean boquillas Ø8mm Victaulic; pH agua 8.8 favorece precipitación de carbonatos",
        "Contramedida_Rapida": "Dosificación de emergencia de ácido clorhídrico al 10% para bajar dureza; limpieza mecánica de boquillas accesibles; reducir carga térmica de equipos 30%",
        "Contramedida": "Limpieza química total de boquillas con solución de ácido clorhídrico 5% + inhibidor de corrosión; reemplazar dosificadora Nalco con modelo con alarma GSM de nivel mínimo; instalar analizador de dureza en línea con control automático de dosificación; programa de limpieza semestral de boquillas"
    }
]

# ─── Funciones de estilo ──────────────────────────────────────────────────────

def apply_header_style(cell):
    cell.font = Font(bold=True, color="FFFFFF", size=11)
    cell.fill = PatternFill(start_color="1565C0", end_color="1565C0", fill_type="solid")
    cell.alignment = Alignment(horizontal="center", vertical="center", wrap_text=True)
    thin = Side(style='thin', color="FFFFFF")
    cell.border = Border(left=thin, right=thin, top=thin, bottom=thin)


def apply_data_style(cell, row_index: int, is_symptom: bool = False):
    bg = "F5F5F5" if row_index % 2 == 0 else "FFFFFF"
    if is_symptom:
        bg = "E3F2FD" if row_index % 2 == 0 else "BBDEFB"
    cell.fill = PatternFill(start_color=bg, end_color=bg, fill_type="solid")
    cell.alignment = Alignment(vertical="top", wrap_text=True)
    thin = Side(style='thin', color="BDBDBD")
    cell.border = Border(left=thin, right=thin, top=thin, bottom=thin)


# ─── Generación principal ────────────────────────────────────────────────────

def generate_excel(output_path: str = "industrial_knowledge.xlsx") -> str:
    wb = openpyxl.Workbook()
    ws = wb.active
    ws.title = "Base de Conocimiento Industrial"

    headers = [
        "What is the problem", "Why", "Who", "When", "Where", "How", "How much",
        "Symptom_1", "Symptom_2", "Symptom_3", "Symptom_4",
        "Symptom_5", "Symptom_6", "Symptom_7", "Symptom_8",
        "Cause", "Contramedida_Rapida", "Contramedida"
    ]

    # Escribir encabezados
    for col_idx, header in enumerate(headers, 1):
        cell = ws.cell(row=1, column=col_idx, value=header)
        apply_header_style(cell)

    # Congelar primera fila
    ws.freeze_panes = "A2"

    # Escribir datos
    for row_idx, record in enumerate(INDUSTRIAL_DATA, 2):
        for col_idx, header in enumerate(headers, 1):
            value = record.get(header, "")
            cell = ws.cell(row=row_idx, column=col_idx, value=value)
            is_symptom = "Symptom_" in header
            apply_data_style(cell, row_idx, is_symptom)

    # Ajustar anchos de columnas
    column_widths = {
        1: 40, 2: 45, 3: 25, 4: 25, 5: 30, 6: 40, 7: 30,
        8: 25, 9: 25, 10: 25, 11: 25, 12: 25, 13: 25, 14: 25, 15: 25,
        16: 50, 17: 50, 18: 60
    }
    for col_num, width in column_widths.items():
        ws.column_dimensions[get_column_letter(col_num)].width = width

    # Ajustar altura de filas
    ws.row_dimensions[1].height = 35
    for row_idx in range(2, len(INDUSTRIAL_DATA) + 2):
        ws.row_dimensions[row_idx].height = 80

    # Agregar hoja de metadatos
    meta_ws = wb.create_sheet("Metadatos")
    meta_ws["A1"] = "Archivo"
    meta_ws["B1"] = "Base de Conocimiento Industrial - POC RAG"
    meta_ws["A2"] = "Total de registros"
    meta_ws["B2"] = len(INDUSTRIAL_DATA)
    meta_ws["A3"] = "Fecha de generación"
    meta_ws["B3"] = datetime.now().strftime("%Y-%m-%d %H:%M:%S")
    meta_ws["A4"] = "Versión"
    meta_ws["B4"] = "1.0.0"
    meta_ws["A5"] = "Categorías"
    meta_ws["B5"] = "Hidráulica, Eléctrico, Mecánico, Automatización, Proceso, Instrumentación"

    wb.save(output_path)
    print(f"✅ Excel generado: {output_path}")
    print(f"   📊 Total de registros: {len(INDUSTRIAL_DATA)}")
    print(f"   📋 Columnas: {len(headers)}")
    return output_path


def upload_to_gcs(local_path: str, bucket_name: str, blob_name: Optional[str] = None) -> None:
    try:
        from google.cloud import storage
    except ImportError:
        print("Error: google-cloud-storage no instalado. Ejecuta: pip install google-cloud-storage")
        return

    blob_name = blob_name or os.path.basename(local_path)
    client = storage.Client()
    bucket = client.bucket(bucket_name)
    blob = bucket.blob(blob_name)
    blob.upload_from_filename(local_path)
    print(f"✅ Archivo subido a: gs://{bucket_name}/{blob_name}")


# ─── CLI ─────────────────────────────────────────────────────────────────────

if __name__ == "__main__":
    parser = argparse.ArgumentParser(
        description="Genera archivo Excel con datos industriales para el sistema RAG"
    )
    parser.add_argument(
        "--output", default="industrial_knowledge.xlsx",
        help="Ruta del archivo Excel de salida (default: industrial_knowledge.xlsx)"
    )
    parser.add_argument(
        "--upload", action="store_true",
        help="Subir el archivo a GCS después de generar"
    )
    parser.add_argument(
        "--bucket", default=None,
        help="Nombre del bucket GCS (requerido si --upload está activo)"
    )
    parser.add_argument(
        "--blob-name", default=None,
        help="Nombre del blob en GCS (default: nombre del archivo)"
    )

    args = parser.parse_args()

    output_file = generate_excel(args.output)

    if args.upload:
        if not args.bucket:
            print("Error: --bucket es requerido cuando se usa --upload")
            sys.exit(1)
        upload_to_gcs(output_file, args.bucket, args.blob_name)
