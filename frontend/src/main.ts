/// <reference types="@angular/localize" />

import { bootstrapApplication } from '@angular/platform-browser';
import { appConfig } from './app/app.config';
import { App } from './app/app';
import { prepareHydration } from './environments/hydration';

// Start the app in a task of its own, after the bundle has been evaluated: two shorter main-thread tasks instead of
// one long one (Total Blocking Time), at the cost of one turn of the event loop.
setTimeout(() => {
  prepareHydration();
  bootstrapApplication(App, appConfig).catch((err) => console.error(err));
});
