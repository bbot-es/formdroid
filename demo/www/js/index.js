/* global FormDroid */
document.addEventListener('deviceready', () => {
  const status = document.getElementById('status');
  FormDroid.validations.register("business", {
    telefono(value) {
      return value.replace(/\D/g, "").length === 9 || "Introduce un WhatsApp de nueve cifras.";
    }
  });
  FormDroid.onEvent(event => {
    if (event.type === 'validation') status.textContent = event.valid ? 'Dato válido.' : event.message;
    if (event.type === 'input') status.textContent = `Editando ${event.id}: ${event.value}`;
    if (event.type === 'previous') status.textContent = 'Campo anterior';
    if (event.type === 'next') status.textContent = 'Campo siguiente';
    if (event.type === 'hide') status.textContent = 'Edición finalizada.';
  });
  FormDroid.attach(document)
    .then(() => { status.textContent = 'FormDroid está listo. Toca un campo.'; })
    .catch(error => { status.textContent = `No se pudo abrir FormDroid: ${error}`; });
  document.getElementById('show-values').addEventListener('click', () => {
    const values = [...document.querySelectorAll('input,select')].map(field => `${field.id || field.name}: ${field.value}`).join(' · ');
    status.textContent = values;
  });
}, {once:true});
