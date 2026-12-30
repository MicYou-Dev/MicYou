import test from 'node:test';
import assert from 'node:assert/strict';
import { renderSafeMarkdown } from '../src/shared/lib/markdown.ts';
import { analyzeError } from '../src/features/connection/utils/connectionError.ts';

test('renderSafeMarkdown blocks javascript/vbscript/data links and script tags after markdown expansion', () => {
  const md = [
    '# Title',
    '[bad](javascript:alert(1))',
    '![xss](javascript:alert(2))',
    '[good](https://micyou.top/docs)',
    '<script>alert(3)</script>',
    '<img src="x" onerror="alert(4)">',
  ].join('\n\n');
  const html = renderSafeMarkdown(md);
  assert.doesNotMatch(html, /javascript:/i);
  assert.doesNotMatch(html, /<script/i);
  assert.doesNotMatch(html, /onerror=/i);
  assert.match(html, /href="https:\/\/micyou\.top\/docs"/);
});

test('analyzeError classifies core error messages accurately', () => {
  assert.equal(analyzeError('Address already in use'), 'PortInUse');
  assert.equal(analyzeError('ADB devices command failed'), 'AdbCommandFailed');
  assert.equal(analyzeError('No USB devices found'), 'UsbConnectionFailed');
  assert.equal(analyzeError('Invalid handshake from client'), 'HandshakeFailed');
  assert.equal(analyzeError('UDP port error'), 'UdpPortBlocked');
  assert.equal(analyzeError('something unexpected'), 'UnknownError');
});
