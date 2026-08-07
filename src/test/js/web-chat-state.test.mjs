import test from 'node:test';
import assert from 'node:assert/strict';
import {
  applyStreamEvent,
  beginSend,
  canSend,
  createInitialState,
  switchConversation
} from '../../main/resources/static/web-chat-state.js';

test('initial state invites the first message', () => {
  const state = createInitialState();
  assert.equal(state.phase, 'EMPTY');
  assert.deepEqual(state.messages, []);
  assert.equal(canSend(state, 'hello'), true);
});

test('beginSend appends one user message and blocks duplicate submission', () => {
  const initial = createInitialState();
  const sending = beginSend(initial, {
    id: 'client-1',
    content: 'hello'
  });

  assert.equal(sending.phase, 'STREAMING');
  assert.equal(sending.messages.length, 2);
  assert.equal(sending.messages[0].role, 'USER');
  assert.equal(sending.messages[1].status, 'STREAMING');
  assert.equal(canSend(sending, 'again'), false);
});

test('stream deltas accumulate and completion unlocks the composer', () => {
  let state = beginSend(createInitialState(), {
    id: 'client-1', content: 'hello'
  });
  state = applyStreamEvent(state, {
    type: 'message.started', data: {messageId: 'server-1'}
  });
  state = applyStreamEvent(state, {
    type: 'message.delta', data: {content: 'first '}
  });
  state = applyStreamEvent(state, {
    type: 'message.delta', data: {content: 'second'}
  });
  state = applyStreamEvent(state, {
    type: 'message.completed', data: {conversationId: '7'}
  });

  assert.equal(state.messages.at(-1).content, 'first second');
  assert.equal(state.messages.at(-1).status, 'COMPLETED');
  assert.equal(state.phase, 'READY');
  assert.equal(canSend(state, 'next'), true);
});

test('failure keeps the user message and exposes a retryable error', () => {
  const sending = beginSend(createInitialState(), {
    id: 'client-1', content: 'hello'
  });
  const failed = applyStreamEvent(sending, {
    type: 'message.failed',
    data: {code: 'TIMEOUT', message: '处理超时，请重试'}
  });

  assert.equal(failed.phase, 'ERROR');
  assert.equal(failed.messages[0].content, 'hello');
  assert.equal(failed.messages.at(-1).status, 'FAILED');
  assert.equal(failed.messages.at(-1).error, '处理超时，请重试');
});

test('switchConversation replaces messages and clears stream state', () => {
  const switched = switchConversation(
    beginSend(createInitialState(), {id: 'client-1', content: 'hello'}),
    '9',
    [{id: '1', role: 'ASSISTANT', content: 'history', status: 'COMPLETED'}]
  );

  assert.equal(switched.conversationId, '9');
  assert.equal(switched.phase, 'READY');
  assert.equal(switched.messages.length, 1);
  assert.equal(switched.messages[0].content, 'history');
});
