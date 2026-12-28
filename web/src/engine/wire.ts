/** The parts of Nouride's wire shapes that this client uses. Rewritten from docs/EVENTS.md and packages/wire; other keys are ignored. */
export interface Row { seq: number; at: number; turnId: string; agentId: string; gatewayId: string; chatId: string; kind: string; data: Record<string, unknown> }
export interface WireStep { seq: number; at: number; kind: string; text: string; ms?: number; callId?: string; name?: string; error?: boolean; outcome?: string; page?: string; approvalId?: string; like?: string }
export interface WireFile { name: string; bytes?: number; direction: "in" | "out"; url?: string }
export interface WireTurn {
  id: string; messageId?: string; system?: boolean; attachments?: WireFile[]; status: string; prompt: string; reply: string; error?: string; model?: string;
  startedAt: number; endedAt?: number; steps: WireStep[]; question?: { text: string; choices: string[] }; cause?: { via: string };
}
export interface WireSession { id: string; agentId: string; chatId: string; gatewayId: string; updatedAt: number; running?: boolean; title?: string; kind?: string }
export interface WireTranscript { session: { writable: boolean } | null; earlier: { role: "user" | "assistant"; content: string; timestamp?: number }[]; turns: WireTurn[] }
export interface WireAgent { id: string; displayName: string; headline?: string | null; enabled: boolean; provider: string; model: string; effort?: string | null; activity?: { lastWorkedAt?: number | null } }
export interface WireApproval { id: string; tool: string; reason?: string; grantable?: boolean; preview?: { kind: string; command?: string; path?: string; json?: string; lines?: number; hunk?: { sign: string; text: string }[] } }
export interface WireChoices { model: { own: string; chosen?: string }; effort: { own?: string; chosen?: string }; efforts: string[]; cli?: { models: { value: string; name?: string }[] } }
export interface WireCollection { id: string; name: string; agents: string[] | null; archived: boolean }
