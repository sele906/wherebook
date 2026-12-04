import { ApiError } from '@/api';

/*
 * 요청이 몰려 백엔드가 바로 거절했을 때(503, code SERVICE_BUSY) 보여줄 문구. 동선 추천·책 상세가 같은 말을 쓴다.
 * 백엔드가 외부 API 대기열이나 동시 동선 계산 수가 넘치면 일을 시작하기 전에 거절한다 (Retry-After: 5).
 * code로 판단한다: 배포·깨어나는 중의 503은 몰린 게 아니라서 일반 실패 문구를 쓴다.
 * 자동으로 다시 부르지 않는다 (몰린 요청이 같은 박자로 다시 몰림). 사용자가 "다시 시도"를 누른다.
 * 문구는 서버 message 대신 여기 것을 쓴다 (영어 전환 때 프론트에서 옮기도록).
 */
// \n 줄바꿈은 쓰는 곳의 .noticeTitle이 white-space: pre-line이라 보인다
export const BUSY_MESSAGE = '지금 이용하는 사람이 많아요.\n잠시 후 다시 시도해 주세요.';

export function isServiceBusy(error) {
    return error instanceof ApiError && error.code === 'SERVICE_BUSY';
}
