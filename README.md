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
