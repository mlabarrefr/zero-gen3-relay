// ESLint du projet (CONVENTIONS.md) : JS de page.html et sw.src.js
import js from "@eslint/js";
import globals from "globals";
import security from "eslint-plugin-security";
import nounsan from "eslint-plugin-no-unsanitized";
export default [
  js.configs.recommended,
  security.configs.recommended,
  {
    plugins: { "no-unsanitized": nounsan },
    languageOptions: {
      ecmaVersion: 2022,
      sourceType: "script",
      globals: { ...globals.browser, ...globals.serviceworker, __ICONS__: "readonly", __PREFIX__: "readonly", __PACK__: "readonly" },
    },
    rules: {
      "no-unsanitized/method": "error",
      "no-unsanitized/property": "error",
      "no-unused-vars": ["error", { args: "none", caughtErrors: "none" }],
      eqeqeq: ["error", "smart"],
      "no-var": "error",
      complexity: ["error", 10],
      "max-lines-per-function": ["error", { max: 40, skipBlankLines: true, skipComments: true }],
      "max-statements-per-line": ["error", { max: 1 }],
      curly: ["error", "all"],
    },
  },
];
