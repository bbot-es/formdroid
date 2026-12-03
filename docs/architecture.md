# Arquitectura de FormDroid

FormDroid es un plugin Cordova para Android. Su propósito es ofrecer una edición
nativa y estable junto al teclado sin trasladar la lógica del formulario a Java.

```text
Formulario HTML
  │ foco, atributos y validación
  ▼
www/formdroid.js ── Cordova exec ──► FormDroid.java
  ▲                                      │
  └──── input/change/previous/next ◄─────┘
                 tarjeta Android
```

## Responsabilidades

### Formulario HTML

Declara los campos y mantiene los datos. `required`, `type`, `maxlength`,
`data-validation` y `data-formdroid-rules` describen el campo. Los listeners de
la aplicación, Vue, FormKit u otro sistema siguen recibiendo los eventos normales.

### Puente JavaScript

Encuentra solo los campos que usan teclado dentro de `form[formdroid]` o que
llevan `data-formdroid`. Deriva la etiqueta, icono, límites y estilo, los entrega
a Android y transforma de vuelta los eventos nativos en eventos del input original.

También ejecuta reglas HTML básicas y validadores registrados. Una regla puede
ser asíncrona; su resultado únicamente informa a la tarjeta, no reemplaza el
criterio de negocio de la aplicación.

### Tarjeta Android

Se inserta en el contenido de la `Activity` con `adjustResize`, por lo que queda
encima del teclado. Contiene etiqueta, editor, navegación, revelado de contraseña
y un espacio reservado para el error. Ese espacio evita que el editor salte al
aparecer una validación.

La tarjeta no conserva una copia independiente del formulario: recibe el valor
activo y emite cambios de vuelta al puente.

## Extenderlo sin romper el contrato

- Añade atributos HTML o metadatos al payload del puente antes de añadir estado
  paralelo en Java.
- Mantén los eventos de vuelta pequeños y explícitos: `input`, `validation`,
  `previous`, `next` y `layout`.
- No incluyas `select`, radios ni botones en el recorrido del teclado.
- Si un cambio afecta al diseño, prueba tema heredado y variables CSS además de
  un tema configurado en JavaScript.
