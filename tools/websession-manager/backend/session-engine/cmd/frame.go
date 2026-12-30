package main

type Frame struct {
	Type       string `json:"type"`
	SessionId  string `json:"sessionId"`
	Host       string `json:"host,omitempty"`
	Username   string `json:"username,omitempty"`
	AuthType   string `json:"authType,omitempty"`
	PrivateKey string `json:"privateKey,omitempty"`
	Password   string `json:"password,omitempty"`
	Port       int    `json:"port,omitempty"`
	Data       string `json:"data,omitempty"`
	Message    string `json:"message,omitempty"`
	Cols       int    `json:"cols,omitempty"`
	Rows       int    `json:"rows,omitempty"`

	Algorithm   string `json:"algorithm,omitempty"`
	Fingerprint string `json:"fingerprint,omitempty"`
	Accepted    bool   `json:"accepted,omitempty"`
}
