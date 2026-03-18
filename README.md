# VerdaderoOFalso (VoF) — Minecraft Fabric Mod

> Mod de servidor para **Fabric 1.21.1** que implementa un juego de **Verdadero o Falso** con zonas de cristal, barra de jefe, temporizador, y eliminación automática.

![Minecraft 1.21.1](https://img.shields.io/badge/Minecraft-1.21.1-brightgreen)
![Fabric](https://img.shields.io/badge/Loader-Fabric-blue)
![Server Side](https://img.shields.io/badge/Side-Server--only-orange)

---

## Características

- 🟢🔴 **Zonas de cristal** marcadas en el mundo (vidrio verde = Verdadero, rojo = Falso)
- 📊 **Barra de jefe** con la pregunta y temporizador descendente
- ⏱️ **Temporizador configurable** (5–600 segundos, por defecto 30)
- 🏆 **Detección automática de ganador** cuando queda 1 jugador
- ❌ **Eliminación** al caer en la fosa de la zona incorrecta → teleport a zona de perdedores
- 🌍 **Multi-mundo**: las zonas funcionan en cualquier dimensión (Overworld, Nether, End, etc.)
- 💾 **Persistencia**: las zonas se guardan en el config y sobreviven reinicios del servidor
- 🔒 **Permisos**: compatible con Fabric Permissions API / LuckPerms
- ⚙️ **Mensajes del chat 100% configurables** en `config/verdaderoofalso.json`
- 🔌 **Server-side only**: no requiere que los clientes tengan el mod instalado

---

## Instalación

1. Instalar **[Fabric Loader](https://fabricmc.net/use/installer/)** en el servidor
2. Instalar **[Fabric API](https://modrinth.com/mod/fabric-api)** en la carpeta `mods/`
3. Copiar `verdaderoofalso-1.0.0.jar` en la carpeta `mods/`
4. Iniciar el servidor — el config se crea automáticamente en `config/verdaderoofalso.json`

> **No se requiere ningún mod en el cliente.**

---

## Comandos

### Configuración de zonas (OP)

| Comando | Descripción |
|---------|-------------|
| `/vof cristal1` | Parate encima del centro → pone vidrio **verde** (zona VERDADERO) en un área de 9×9 |
| `/vof cristal2` | Parate encima del centro → pone vidrio **rojo** (zona FALSO) en un área de 9×9 |
| `/vof perdedores` | Marca dónde se teletransportan los eliminados |
| `/vof posinicio` | Marca dónde aparecen los jugadores al usar `/vof unirse` |

> Las zonas se guardan automáticamente y persisten entre reinicios.

---

### Ciclo del evento (OP)

| Comando | Descripción |
|---------|-------------|
| `/vof iniciar` | Inicia el evento, resetea participantes y eliminados |
| `/vof abierto` | Abre las inscripciones (jugadores pueden unirse) |
| `/vof cerrado` | Cierra las inscripciones |
| `/vof p <segundos> <pregunta con espacios>` | Lanza una pregunta con temporizador |
| `/vof r <true\|false\|v\|f>` | Revela la respuesta |
| `/vof stop` | Cancela el evento |
| `/vof info` | Muestra el estado actual del evento y zonas |
| `/vof configreload` | Recarga el config sin reiniciar el servidor |

---

### Comandos de jugadores (sin OP)

| Comando | Descripción |
|---------|-------------|
| `/vof unirse` | Se une al evento (teleportado a PosInicio si está configurado) |
| `/vof salir` | Abandona el evento voluntariamente |
| `/vof jugadores` | Lista participantes activos y eliminados |

---

## Flujo de una partida

```
1. /vof cristal1       ← (una vez) marca zona verde
2. /vof cristal2       ← (una vez) marca zona roja
3. /vof perdedores     ← (una vez) marca zona de perdedores
4. /vof posinicio      ← (una vez, opcional) marca spawn de jugadores

── Por cada ronda ──────────────────────────────
5. /vof iniciar        ← resetea el evento
6. /vof abierto        ← los jugadores usan /vof unirse
7. /vof cerrado        ← cierra inscripciones
8. /vof p 30 ¿La tierra es plana?   ← lanza la pregunta
   → Los jugadores caminan hacia zona verde o roja
9. /vof r false        ← revela la respuesta
   → El vidrio rojo desaparece, jugadores caen, son teletransportados
   → Se anuncia si hay ganador o si todos perdieron
10. (repetir desde 8 para más rondas, cristales no se resetean)
```

---

## Mecánica de las zonas

Cada zona es un **cuadrado de 9×9 bloques** (±4 desde el centro):

```
  Al marcar /vof cristal1 o cristal2:
  ░░░░░░░░░    ← vidrio verde/rojo colocado en el suelo

  Al revelar la respuesta incorrecta:
  ░░░░░░░░░    ← vidrio desaparece
  (vacío)      ← jugadores caen
  ─────────    ← piso

  Después de 3 segundos:
  → TP a zona perdedores
  → vidrio restaurado para la próxima ronda
```

---

## Configuración

El archivo `config/verdaderoofalso.json` se crea automáticamente con valores por defecto.  
Editalo y usá `/vof configreload` para aplicar los cambios.

### Mensajes configurables

Todos los mensajes del chat son editables. Placeholders disponibles:

| Placeholder | Descripción |
|-------------|-------------|
| `{player}` | Nombre del jugador |
| `{count}` | Cantidad de jugadores activos |
| `{question}` | Texto de la pregunta |
| `{time}` | Segundos restantes |
| `{answer}` | VERDADERO o FALSO |
| `{players}` | Lista de jugadores (eliminados) |

### Permisos configurables

```json
"perm_admin": "vof.admin",
"perm_play":  "vof.play"
```

Sin plugin de permisos: `vof.admin` requiere OP nivel 2, `vof.play` permite a todos.  
Con **LuckPerms**:
```
/lp group default permission set vof.play true
/lp user <admin> permission set vof.admin true
```

---

## Desconexiones

Si un jugador se desconecta durante una pregunta activa → es eliminado automáticamente.  
Si se desconecta durante OPEN/CLOSED → sale del evento sin ser eliminado (puede volver a unirse).

---

## Construcción desde el código fuente

**Requisitos:** JDK 21

```bash
git clone https://github.com/tuusuario/VerdaderoOFalsoMod.git
cd VerdaderoOFalsoMod
.\gradlew.bat build        # Windows
./gradlew build            # Linux/Mac
```

El JAR se genera en `build/libs/verdaderoofalso-1.0.0.jar`.

---

## Compatibilidad

| Elemento | Versión |
|----------|---------|
| Minecraft | 1.21.1 |
| Fabric Loader | ≥ 0.16.0 |
| Fabric API | 0.110.0+1.21.1 |
| Java | 21 |

---

## Licencia

MIT
