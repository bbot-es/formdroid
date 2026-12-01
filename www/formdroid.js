"use strict";

const exec = cordova.require("cordova/exec");
let listener = null;
let attached = null;
let attachedFields = [];
let activeField = null;
const validationRegistry = new Map();

const send = (action, payload = {}) => new Promise((resolve, reject) =>
  exec(resolve, reject, "FormDroid", action, [payload])
);

const rulesFor = field => {
  let rules;
  try { rules = JSON.parse(field.dataset.formdroidRules || "{}"); } catch { rules = {}; }
  if (field.required) rules.required = true;
  if (field.matches("input[type=email]")) rules.email = true;
  if (field.matches("input[type=tel]")) rules.phone = true;
  return rules;
};
const validationNamesFor = field => String(field.dataset.validation || "")
  .split(/[\s,]+/).map(name => name.trim()).filter(Boolean);
const validationValuesFor = field => Object.fromEntries(
  [...(field.form?.elements || [])].filter(element => element.name || element.id)
    .map(element => [element.name || element.id, element.value])
);
const validationResult = (result, fallback = "El dato no es válido.") => {
  if (result === undefined || result === true || result == null) return {valid:true, message:""};
  if (result === false) return {valid:false, message:fallback};
  if (typeof result === "string") return {valid:false, message:result};
  return {valid:result.valid !== false, message:result.message || (result.valid === false ? fallback : "")};
};
const standardValidation = field => {
  const value = String(field.value || "").trim();
  const rules = rulesFor(field);
  if (rules.required && !value) return {valid:false, message:rules.requiredMessage || "Completa este campo."};
  if (rules.minLength > 0 && value.length < rules.minLength) return {valid:false, message:rules.lengthMessage || "El valor es demasiado corto."};
  if (rules.maxLength > 0 && value.length > rules.maxLength) return {valid:false, message:rules.lengthMessage || "El valor es demasiado largo."};
  if (value && rules.email && !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(value)) return {valid:false, message:rules.formatMessage || "Introduce un correo válido."};
  if (value && rules.phone && !/^\d{8,15}$/.test(value.replace(/\D/g, ""))) return {valid:false, message:rules.formatMessage || "Introduce un teléfono válido."};
  if (value && rules.pattern) {
    try { if (!(new RegExp(rules.pattern)).test(value)) return {valid:false, message:rules.formatMessage || "El formato no es válido."}; }
    catch { /* Una expresión inválida no bloquea la edición. */ }
  }
  return {valid:true, message:""};
};
const runRegisteredValidation = async field => {
  const standard = standardValidation(field);
  if (!standard.valid) return standard;
  for (const name of validationNamesFor(field)) {
    const validate = validationRegistry.get(name);
    if (!validate) continue;
    try {
      const result = validationResult(await validate(field.value, {
        field, form:field.form, values:validationValuesFor(field), name
      }));
      if (!result.valid) return result;
    } catch (error) {
      return {valid:false, message:error?.message || "No se pudo validar el dato."};
    }
  }
  return {valid:true, message:""};
};

const maxLengthFor = field => {
  const rules = rulesFor(field);
  const declared = Number(field.maxLength);
  return declared > 0 ? declared : Number(field.dataset.formdroidMaxlength || rules.maxLength || 255);
};
const maxLinesFor = field => Math.max(1, Number(
  field.dataset.formdroidMaxlines || (field.matches("textarea") ? field.rows || 3 : 1)
));

const fieldType = field => {
  if (field.matches("button,input[type=button],input[type=submit],input[type=reset]")) return "button";
  if (field.matches("input[type=password]")) return "password";
  if (field.matches("input[type=tel]")) return "tel";
  if (field.matches("input[type=email]")) return "email";
  if (field.matches("input[type=number]")) return "number";
  if (field.matches("textarea")) return "textarea";
  if (field.matches("select")) return "select";
  if (field.matches("input[type=radio]")) return "radio";
  return "text";
};

const isKeyboardField = field => ["text", "tel", "email", "number", "password", "textarea"].includes(fieldType(field));
const isFormDroidField = field => Boolean(field?.matches?.("[data-formdroid]") || field?.closest?.("form[formdroid]"));
const fieldsFor = root => [...new Set([...root.querySelectorAll("[data-formdroid], form[formdroid] input, form[formdroid] textarea")])]
  .filter(field => isFormDroidField(field) && isKeyboardField(field));

const labelElementFor = field => field.id && document.querySelector(`label[for="${CSS.escape(field.id)}"]`);
const fieldLabel = field => {
  const label = labelElementFor(field);
  const labelText = () => {
    if (!label) return "";
    const copy = label.cloneNode(true);
    copy.querySelectorAll(".formdroid-required-marker").forEach(marker => marker.remove());
    return copy.textContent.trim();
  };
  return field.dataset.formdroidLabel || labelText() || field.getAttribute("aria-label") || field.placeholder || "Campo";
};
const fieldLabelIcon = field => {
  const label = labelElementFor(field);
  return field.dataset.formdroidLabelIcon || label?.querySelector("img")?.currentSrc || label?.querySelector("img")?.src || "";
};

const ensureRequiredMarkers = root => {
  if (!document.getElementById("formdroid-required-style")) {
    const style = document.createElement("style");
    style.id = "formdroid-required-style";
    style.textContent = ".formdroid-required-label{display:flex!important;align-items:baseline;gap:8px}.formdroid-required-marker{margin-left:auto;color:#ff6b6b;font-size:.78em;font-weight:700;white-space:nowrap}";
    document.head.append(style);
  }
  fieldsFor(root).forEach(field => {
    const label = labelElementFor(field);
    if (!label) return;
    const marker = label.querySelector(".formdroid-required-marker");
    if (!rulesFor(field).required) { marker?.remove(); return; }
    label.classList.add("formdroid-required-label");
    if (!marker) {
      const hint = document.createElement("span");
      hint.className = "formdroid-required-marker";
      hint.textContent = "* campo obligatorio";
      hint.setAttribute("aria-hidden", "true");
      label.append(hint);
    }
  });
};

const cssColor = value => {
  const rgb = String(value || "").match(/rgba?\((\d+),\s*(\d+),\s*(\d+)/i);
  return rgb ? `#${rgb.slice(1, 4).map(part => Number(part).toString(16).padStart(2, "0")).join("")}` : "";
};
const cssPixels = value => Math.round(Number.parseFloat(value) || 0);
const designFor = field => {
  const label = labelElementFor(field);
  const fieldStyle = getComputedStyle(field);
  const labelStyle = label ? getComputedStyle(label) : fieldStyle;
  const panel = field.closest("[data-formdroid-theme]") || field.form || document.body;
  const panelStyle = getComputedStyle(panel);
  const variable = name => panelStyle.getPropertyValue(name).trim();
  return {
    background: variable("--formdroid-background") || cssColor(panelStyle.backgroundColor),
    field: variable("--formdroid-field") || cssColor(fieldStyle.backgroundColor),
    accent: variable("--formdroid-accent") || cssColor(fieldStyle.borderTopColor),
    text: variable("--formdroid-text") || cssColor(fieldStyle.color),
    muted: variable("--formdroid-muted") || cssColor(labelStyle.color),
    label: cssColor(labelStyle.color),
    radius: cssPixels(fieldStyle.borderTopLeftRadius),
    labelSize: cssPixels(labelStyle.fontSize),
    fieldSize: cssPixels(fieldStyle.fontSize)
  };
};

const placeActiveField = (field, nativeCardHeight = 0) => {
  const fields = attachedFields.filter(candidate => !candidate.disabled && isKeyboardField(candidate));
  const next = fields[fields.indexOf(field) + 1] || field;
  const viewport = window.visualViewport?.height || window.innerHeight;
  const scale = window.devicePixelRatio || 1;
  const usableEnd = Math.max(48, viewport - nativeCardHeight / scale - 16);
  const nextTop = next.getBoundingClientRect().top + window.scrollY;
  window.scrollTo({top:Math.max(0, nextTop - usableEnd), behavior:"smooth"});
};

const fireInput = (field, value) => {
  field.value = value;
  field.dispatchEvent(new Event("input", {bubbles:true}));
  field.dispatchEvent(new Event("change", {bubbles:true}));
};

const api = {
  validations: {
    register(namespace, validators) {
      if (typeof namespace === "string" && typeof validators === "function") {
        validationRegistry.set(namespace, validators);
        return api;
      }
      if (typeof namespace !== "string" || !validators || typeof validators !== "object") {
        throw new TypeError("Usa register(nombre, validadores) o register(nombre, funcion).");
      }
      Object.entries(validators).forEach(([name, validate]) => {
        if (typeof validate === "function") validationRegistry.set(`${namespace}.${name}`, validate);
      });
      return api;
    },
    run(field) { return runRegisteredValidation(field); }
  },
  configure(theme = {}) { return send("configure", {theme}); },
  show(field) {
    if (!isFormDroidField(field) || !isKeyboardField(field)) return Promise.resolve();
    activeField = field;
    window.setTimeout(() => placeActiveField(field), 360);
    return send("show", {
      id:field.dataset.formdroidId || field.id,
      label:fieldLabel(field),
      required:field.required || rulesFor(field).required === true,
      design:designFor(field),
      labelIcon:fieldLabelIcon(field),
      labelIconSize:Math.min(32, Math.max(16, Number(field.dataset.formdroidLabelIconSize || 16))),
      value:field.value || "",
      type:fieldType(field),
      previous:field.dataset.formdroidPrevious !== "false",
      next:field.dataset.formdroidNext !== "false",
      maxLength:maxLengthFor(field),
      maxLines:maxLinesFor(field),
      rules:rulesFor(field)
    });
  },
  hide() { return send("hide"); },
  state(field, {valid, message = ""}) { return send("state", {id:field.dataset.formdroidId || field.id, valid, message}); },
  attach(root = document, {theme = {}} = {}) {
    api.detach();
    const onFocus = event => api.show(event.target).catch(() => {});
    const onBlur = () => {};
    const onInput = event => {
      const field = event.target;
      if (!validationNamesFor(field).length) return;
      runRegisteredValidation(field).then(result => api.state(field, result)).catch(() => {});
    };
    attachedFields = fieldsFor(root);
    ensureRequiredMarkers(root);
    attachedFields.forEach(field => {
      field.addEventListener("focus", onFocus);
      field.addEventListener("blur", onBlur);
      field.addEventListener("input", onInput);
    });
    attached = {root,onFocus,onBlur,onInput};
    return api.configure(theme);
  },
  detach() {
    if (!attached) return;
    attachedFields.forEach(field => {
      field.removeEventListener("focus", attached.onFocus);
      field.removeEventListener("blur", attached.onBlur);
      field.removeEventListener("input", attached.onInput);
    });
    attachedFields = [];
    attached = null;
  },
  onEvent(callback) {
    listener = callback;
    exec(event => {
      listener?.(event);
      if (event.type === "layout" && activeField) {
        placeActiveField(activeField, event.cardHeight || 0);
      }
      if (event.type === "validation") {
        const field = document.getElementById(event.id) || attachedFields.find(field => (field.dataset.formdroidId || field.id) === event.id);
        field?.dispatchEvent(new CustomEvent("formdroidvalidation", {bubbles:true, detail:event}));
      }
      if (event.type === "input") {
        const field = document.getElementById(event.id) || attachedFields.find(field => (field.dataset.formdroidId || field.id) === event.id);
        if (field) fireInput(field, event.value);
      }
      if (event.type === "previous" || event.type === "next") {
        const fields = attachedFields.filter(field =>
          !field.disabled && isKeyboardField(field)
        );
        const index = fields.indexOf(activeField);
        const field = fields[index + (event.type === "next" ? 1 : -1)];
        if (field) { field.focus(); api.show(field).catch(() => {}); }
      }
    }, () => {}, "FormDroid", "listen", []);
  }
};

module.exports = api;
