import test from 'node:test';
import assert from 'node:assert/strict';
import { renderSafeMarkdown } from '../src/shared/lib/markdown.ts';
import { analyzeError } from '../src/features/connection/utils/connectionError.ts';

test('renderSafeMarkdown escapes raw HTML and blocks unsafe URL schemes', () => {
  const md = [
    '# Title',
    '> Quoted line',
    '[bad](javascript:alert(1))',
    '[entity](&#106;avascript:alert(1))',
    '![xss](javascript:alert(2))',
    '[good](https://micyou.top/docs?a=1&b=2)',
    '<script>alert(3)</script>',
    '<img src="x" onerror="alert(4)">',
    '<img/onerror=alert(5) src=x>',
    '<svg onload=alert(6)>',
  ].join('\n\n');
  const html = renderSafeMarkdown(md);
  assert.doesNotMatch(html, /<script/i);
  assert.doesNotMatch(html, /<svg/i);
  assert.doesNotMatch(html, /<img\b/i);
  assert.doesNotMatch(html, /href="[^"]*javascript:/i);
  assert.match(html, /&lt;img\/onerror=alert\(5\) src=x&gt;/);
  assert.match(html, /<blockquote[^>]*>Quoted line<\/blockquote>/);
  assert.match(html, /href="https:\/\/micyou\.top\/docs\?a=1&amp;b=2"/);
  assert.doesNotMatch(html, /&amp;amp;/);
});

test('analyzeError classifies core error messages accurately', () => {
  assert.equal(analyzeError('Address already in use'), 'PortInUse');
  assert.equal(analyzeError('ADB devices command failed'), 'AdbCommandFailed');
  assert.equal(analyzeError('No USB devices found'), 'UsbConnectionFailed');
  assert.equal(analyzeError('Invalid handshake from client'), 'HandshakeFailed');
  assert.equal(analyzeError('UDP port error'), 'UdpPortBlocked');
  assert.equal(analyzeError('something unexpected'), 'UnknownError');
});
