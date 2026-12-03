# Contribuir a FormDroid

Gracias por querer mejorar FormDroid. Antes de proponer código, abre una
incidencia breve con el formulario, el tipo de campo, la versión de Android y el
resultado esperado.

## Principio de diseño

El HTML es la fuente de verdad. La capa Android debe presentar y editar el campo
activo, pero no duplicar el estado de la aplicación ni decidir reglas de negocio.

## Flujo local

1. Crea una aplicación Cordova de prueba o usa `demo/`.
2. Añade el plugin desde esta carpeta: `cordova plugin add ../formdroid`.
3. Prueba en un dispositivo o emulador Android con teclado real.
4. Comprueba texto, `textarea`, contraseña y los límites anterior/siguiente.
5. Comprueba un campo requerido y una validación registrada, incluidos errores de
   una y dos líneas.

## Cambios que aceptamos bien

- Compatibilidad Android y accesibilidad.
- Errores reproducibles con un formulario HTML mínimo.
- Mejoras de navegación y edición que preserven los eventos HTML.
- Documentación y ejemplos que ayuden a integrar el plugin.

No se deben incluir credenciales, datos reales de formularios ni dependencias de
una aplicación concreta.
