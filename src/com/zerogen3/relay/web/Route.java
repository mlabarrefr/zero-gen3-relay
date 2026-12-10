package com.zerogen3.relay.web;

/** Une route de l'API. */
public interface Route {
  /** Réponse à la requête (null : 404). */
  WebServer.Resp handle(Request r);
}
