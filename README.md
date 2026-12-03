# FormDroid

**FormDroid** es un plugin Cordova para Android que mejora la edición de formularios dentro de un WebView. Cuando el usuario entra en un campo, presenta una tarjeta nativa justo encima del teclado con el nombre del dato, su editor, el error y la navegación entre campos.

La página HTML conserva sus inputs y sigue siendo la fuente de datos. FormDroid no reemplaza el formulario: lo hace más cómodo de editar en Android.

## El formulario es la declaración

FormDroid **lee el HTML del formulario** cuando se ejecuta `FormDroid.attach(...)`. El atributo `formdroid` activa el formulario y los atributos de cada campo describen su comportamiento: `required`, `type`, `maxlength`, `data-validation`, `data-formdroid-rules` y los atributos de presentación.

No hay que repetir la definición en Java ni crear una configuración paralela. La página declara qué es cada campo y qué regla usa; FormDroid toma esa información para construir la tarjeta Android y aplicar las mismas validaciones sobre el input original.

## Qué aporta

- Tarjeta nativa sobre el teclado Android.
- Navegación anterior y siguiente solo entre campos que abren teclado.
- Soporta texto, teléfono, email, número, contraseña y textarea.
- Tab, Mayús+Tab e Intro recorren los campos cuando corresponde.
- Límite de caracteres, número de líneas y botón para mostrar contraseña.
- Respeta el aspecto del formulario HTML y admite un tema propio.
- Las etiquetas de campos obligatorios se muestran directamente en el formulario.
- Validaciones estándar y reglas de negocio registrables por la aplicación.

## Instalación

Desde un proyecto Cordova:

```bash
cordova plugin add formdroid
```

Durante desarrollo local:

```bash
cordova plugin add ../formdroid
```

## Activar un formulario

Basta con marcar el formulario. FormDroid detecta automáticamente sus campos editables:

```html
<form formdroid>
  <label for="business-name">Nombre comercial</label>
  <input id="business-name" name="name" required maxlength="80">

  <label for="business-phone">WhatsApp</label>
  <input id="business-phone" name="phone" type="tel" required>
</form>
```

Al iniciar la pantalla:

```js
FormDroid.attach(document, {
  theme: {
    background: "#211a16",
    accent: "#e7bd4d",
    text: "#ffffff"
  }
});
```

`select`, radios, checks y botones no se incluyen en el recorrido porque no necesitan teclado. El modo previo `data-formdroid` en un campo sigue siendo compatible para formularios ya creados.

## Atributos HTML

FormDroid aprovecha atributos normales del formulario:

```html
<input required type="email" maxlength="160">
<textarea maxlength="240" rows="4" data-formdroid-maxlines="4"></textarea>
<input type="password" data-formdroid-label-icon="img/key.png"
       data-formdroid-label-icon-size="24">
```

- `required`: muestra `* campo obligatorio` junto a la etiqueta y valida el dato.
- `type="email"`, `type="tel"`, `type="number"`, `type="password"`: adapta el teclado y la tarjeta.
- `maxlength`: limita el texto también en el editor nativo.
- `data-formdroid-maxlines`: máximo de líneas para un `textarea`.
- `data-formdroid-label` y `data-formdroid-label-icon`: personalizan la vitola nativa.

## Validaciones estándar

La tarjeta aplica las reglas declaradas con HTML y con `data-formdroid-rules`:

```html
<input
  required
  type="tel"
  data-formdroid-rules='{
    "phone": true,
    "minLength": 9,
    "requiredMessage": "Indica un WhatsApp válido.",
    "formatMessage": "Revisa el formato del teléfono."
  }'>
```

Las reglas disponibles son `required`, `email`, `phone`, `minLength`, `maxLength` y `pattern`.

## Validaciones de negocio

La aplicación conserva sus propias reglas y las registra bajo un espacio de nombres. Así FormDroid no conoce `business`, clientes ni servicios remotos.

```js
business.validations = {
  telefono(value) {
    const phone = value.replace(/\D/g, "");

    return phone.length === 9
      ? { valid: true }
      : { valid: false, message: "Introduce un WhatsApp válido." };
  },

  nif(value) {
    return { valid: value.length >= 8, message: "NIF, NIE o CIF no válido." };
  }
};

FormDroid.validations.register("business", business.validations);
```

Cada función recibe el valor y un contexto:

```js
telefono(value, { field, form, values, name }) {
  // values contiene los valores del formulario en ese instante.
  // Puede devolver Promise para una validación remota.
}
```

En HTML solo se declara qué regla usa el campo:

```html
<input name="telefono" type="tel" required data-validation="business.telefono">
<input name="nif" data-validation="business.nif">
```

Una regla puede devolver:

```js
true
false
"Texto del error"
{ valid: true }
{ valid: false, message: "Texto del error" }
```

También se puede registrar una única regla:

```js
FormDroid.validations.register("business.telefono", business.validations.telefono);
```

Las reglas de negocio se ejecutan desde el mismo input HTML que usa la página; FormDroid recibe su resultado para mostrarlo en la tarjeta nativa y controlar la navegación.

## Eventos

```js
FormDroid.onEvent(event => {
  if (event.type === "input") {
    // event.id, event.value
  }

  if (event.type === "validation") {
    // event.id, event.valid, event.message
  }
});
```

Los inputs originales siguen lanzando sus eventos `input` y `change`, por lo que Vue, FormKit u otro renderizador pueden seguir controlando el estado del formulario.

## Contrato entre la página y Android

FormDroid tiene dos partes: el puente JavaScript lee y actualiza el formulario; la
parte Android dibuja el editor nativo sobre el teclado. La página sigue siendo la
propietaria del valor y de las reglas de negocio.

1. El foco de un campo activa `FormDroid.show(field)`.
2. Android envía cada cambio al input original como eventos `input` y `change`.
3. La página valida el valor y FormDroid presenta el resultado en la tarjeta.
4. Anterior, siguiente, Tab, Mayús+Tab e Intro cambian el foco entre campos con teclado.

Por ese motivo, un formulario que ya funciona en el navegador sigue funcionando
sin una segunda fuente de estado en Java. El diagrama completo está en
[docs/architecture.md](docs/architecture.md).

## API pública

```js
FormDroid.attach(root?, { theme? })
FormDroid.detach()
FormDroid.configure(theme)
FormDroid.show(field)
FormDroid.hide()
FormDroid.state(field, { valid, message })
FormDroid.onEvent(callback)
FormDroid.validations.register(namespace, validators)
FormDroid.validations.run(field)
```

`attach()` puede recibir `document`, un formulario o cualquier nodo que contenga
formularios marcados. Llamarlo de nuevo desengancha los listeners anteriores.

`state()` permite a una aplicación que valida fuera del evento `input` comunicar
el resultado a la tarjeta:

```js
const field = document.querySelector('#email');
FormDroid.state(field, {
  valid: false,
  message: 'Introduce un correo válido.'
});
```

## Tema y diseño heredado

Por defecto, FormDroid toma colores, bordes y tamaños del input, su etiqueta y el
contenedor más cercano. También puede usar variables CSS en el formulario o en un
contenedor con `data-formdroid-theme`:

```css
.mi-formulario {
  --formdroid-background: #211a16;
  --formdroid-field: #2e2420;
  --formdroid-accent: #e7bd4d;
  --formdroid-text: #ffffff;
  --formdroid-muted: #c9c1b6;
}
```

Los valores de `theme` pasados a `attach()` o `configure()` permiten fijar el
mismo aspecto desde JavaScript. No se modifican los estilos del formulario salvo
la pequeña marca visual de campo obligatorio.

## Compatibilidad y límites

- Requiere Cordova y Android; no intenta sustituir el formulario en navegador,
  iOS ni escritorio.
- Debe ejecutarse después de que el formulario exista en el DOM.

## Comunidad y contribuciones

FormDroid se publica como una utilidad independiente para la comunidad Cordova.
No depende de BitBot ni de una aplicación concreta. Las aportaciones más valiosas
son reproducciones pequeñas de problemas reales en Android, mejoras de
accesibilidad y pruebas en versiones de dispositivo y teclado que aún no estén
cubiertas.

Antes de enviar código, consulta [CONTRIBUTING.md](CONTRIBUTING.md). Para un
fallo, abre una incidencia con un formulario HTML mínimo, la versión de Cordova,
la versión de Android, el teclado utilizado y el comportamiento esperado. No
incluyas datos personales ni formularios de producción.

## Licencia

Apache-2.0. Consulta [LICENSE](LICENSE).
- Solo entran en la navegación `input` de texto, teléfono, correo, número,
  contraseña y `textarea`.
- `select`, radio, checkbox y botones mantienen su comportamiento HTML normal.
- Las validaciones remotas pueden devolver una `Promise`, pero la aplicación debe
  decidir cómo gestiona su red, reintentos y seguridad.

## Desarrollo y contribuciones

El plugin tiene una demo Cordova en `demo/`. Para probar cambios Android, añádela
a un proyecto Cordova y ejecuta el destino Android desde Android Studio o Cordova.

```bash
cordova plugin add ../formdroid
cordova platform add android
cordova run android
```

Para una contribución, abre primero una incidencia con el caso de uso y conserva
el contrato principal: el DOM es la fuente de verdad; Android presenta y edita el
campo activo. Consulta [CONTRIBUTING.md](CONTRIBUTING.md) para el flujo completo.
